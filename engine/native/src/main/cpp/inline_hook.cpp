#include "inline_hook.h"

#include <sys/mman.h>
#include <unistd.h>

#include <cstdint>
#include <cstdio>
#include <cstring>
#include <map>
#include <mutex>

#include "log.h"

namespace cortex::hook {
namespace {

constexpr size_t kPatchSize = 16;       // LDR x17, #8 ; BR x17 ; .quad target
constexpr size_t kTrampolineSize = 256;

struct PatchRecord {
    void* target;
    uint8_t original[kPatchSize];
};

std::mutex g_mutex;
std::map<void*, PatchRecord> g_patches;

bool isAdrp(uint32_t insn) { return (insn & 0x9F000000u) == 0x90000000u; }
bool isLdrLiteral(uint32_t insn) { return (insn & 0x3B000000u) == 0x18000000u; }
bool isBranch(uint32_t insn) { return (insn & 0x7C000000u) == 0x14000000u; }

/** ADRP Rd, label — absolute address of the page it computes. */
uint64_t adrpTarget(uint32_t insn, uintptr_t pc) {
    const int64_t immlo = (insn >> 29) & 0x3;
    const int64_t immhi = (insn >> 5) & 0x7FFFF;
    int64_t imm = (immhi << 2) | immlo;
    if (imm & (1LL << 20)) imm -= (1LL << 21);
    return ((pc & ~0xFFFull) + (static_cast<uint64_t>(imm) << 12));
}

uint32_t regOf(uint32_t insn) { return insn & 0x1Fu; }

bool makeWritable(void* address, size_t len) {
    const long pageSize = sysconf(_SC_PAGESIZE);
    if (pageSize <= 0) return false;
    const uintptr_t start = reinterpret_cast<uintptr_t>(address) & ~(static_cast<uintptr_t>(pageSize) - 1);
    const uintptr_t end = (reinterpret_cast<uintptr_t>(address) + len + pageSize - 1) &
                          ~(static_cast<uintptr_t>(pageSize) - 1);
    return mprotect(reinterpret_cast<void*>(start), end - start, PROT_READ | PROT_WRITE | PROT_EXEC) == 0;
}

void emitAbsoluteBranch(uint32_t* out, uint64_t dest) {
    // LDR x17, #8 ; BR x17 ; .quad dest
    out[0] = 0x58000051u;
    out[1] = 0xD61F0220u;
    memcpy(out + 2, &dest, sizeof(dest));
}

}  // namespace

bool isPatched(const void* target) {
    const auto* code = static_cast<const uint32_t*>(target);
    return code != nullptr && code[0] == 0x58000051u && code[1] == 0xD61F0220u;
}

bool isPatched(const void* target, const void* replacement) {
    if (!isPatched(target) || replacement == nullptr) return false;
    uint64_t destination = 0;
    const auto* bytes = static_cast<const uint8_t*>(target);
    memcpy(&destination, bytes + 8, sizeof(destination));
    return destination == reinterpret_cast<uintptr_t>(replacement);
}

/**
 * Copies the first 16 bytes into a trampoline, rewriting PC-relative
 * instructions so they compute the same addresses from their new location.
 *
 * Handled forms (the ones that appear in libc syscall stubs):
 *   adrp Rd, page         → ldr Rd, <absolute page>
 *   ldr  Xt, literal      → ldr Xt, <absolute literal>
 *   b    label            → absolute branch
 * Anything else that is PC-relative (adr, cbz/tbz, bl) is refused: a wrong
 * guess here corrupts the process, and a refusal is visible in the log.
 */
static bool buildTrampoline(void* target, uint8_t* tramp, char* error, size_t errorLen) {
    const auto* src = static_cast<const uint32_t*>(target);
    auto* out = reinterpret_cast<uint32_t*>(tramp);

    constexpr int kInsnCount = 4;
    constexpr int kMaxOut = kInsnCount * 2 + 4;
    uint64_t literals[kInsnCount];
    int literalCount = 0;
    int outCount = 0;

    for (int i = 0; i < kInsnCount; ++i) {
        const uint32_t insn = src[i];
        const uintptr_t pc = reinterpret_cast<uintptr_t>(target) + i * 4;

        if (isBranch(insn)) {
            // A branch inside the first 16 bytes means the real body lives
            // elsewhere; refusing keeps the mapping "one insn in, one out".
            snprintf(error, errorLen, "branch in prologue (insn %d)", i);
            return false;
        }

        if (isAdrp(insn)) {
            const uint32_t reg = regOf(insn);
            literals[literalCount] = adrpTarget(insn, pc);
            out[outCount++] = 0;  // placeholder, filled after the literal offset is known
            // Remember which slot needs the LDR literal patch.
            // (encoded below, offset known once the pool position is fixed)
            static_cast<void>(reg);
            literalCount++;
            continue;
        }

        if (isLdrLiteral(insn)) {
            const uint32_t rt = regOf(insn);
            const int64_t imm = (insn >> 5) & 0x7FFFF;
            const uint64_t dest = pc + static_cast<uint64_t>(imm) * 4;
            literals[literalCount] = dest;
            out[outCount++] = 0;
            static_cast<void>(rt);
            literalCount++;
            continue;
        }

        // ADR / CBZ / TBZ and friends: copying them verbatim would be wrong.
        if ((insn & 0x1F000000u) == 0x10000000u || (insn & 0x7E000000u) == 0x34000000u ||
            (insn & 0x7E000000u) == 0x36000000u) {
            snprintf(error, errorLen, "unsupported pc-relative insn 0x%08x (index %d)", insn, i);
            return false;
        }

        out[outCount++] = insn;
    }

    if (outCount > kMaxOut) {
        snprintf(error, errorLen, "trampoline overflow");
        return false;
    }

    // Abs jump back to the instruction after the patch.
    const uint64_t resume = reinterpret_cast<uintptr_t>(target) + kPatchSize;
    emitAbsoluteBranch(out + outCount, resume);
    outCount += 4;

    // Literal pool follows the code; rewrite the placeholders now that the
    // distance is known.
    int literalIndex = 0;
    int slot = 0;
    for (int i = 0; i < kInsnCount; ++i) {
        const uint32_t insn = src[i];
        if (isAdrp(insn) || isLdrLiteral(insn)) {
            const uint32_t reg = regOf(insn);
            const uint32_t offsetBytes = (outCount + literalIndex) * 4 - slot * 4;
            out[slot] = 0x58000000u | (((offsetBytes / 4) & 0x7FFFF) << 5) | reg;
            literalIndex++;
        }
        slot++;
    }

    memcpy(out + outCount, literals, literalCount * sizeof(uint64_t));
    return true;
}

bool installInline(void* target, void* replacement, void** original, char* error, size_t errorLen) {
#if !defined(__aarch64__)
    snprintf(error, errorLen, "inline hook is arm64 only");
    return false;
#endif
    if (target == nullptr || replacement == nullptr) {
        snprintf(error, errorLen, "null target or replacement");
        return false;
    }

    std::lock_guard lock(g_mutex);
    if (isPatched(target)) {
        snprintf(error, errorLen, "already patched");
        return false;
    }

    auto* trampoline = static_cast<uint8_t*>(
        mmap(nullptr, kTrampolineSize, PROT_READ | PROT_WRITE | PROT_EXEC,
             MAP_PRIVATE | MAP_ANONYMOUS, -1, 0));
    if (reinterpret_cast<void*>(trampoline) == MAP_FAILED) {
        snprintf(error, errorLen, "mmap trampoline failed");
        return false;
    }
    memset(trampoline, 0, kTrampolineSize);

    if (!buildTrampoline(target, trampoline, error, errorLen)) {
        munmap(trampoline, kTrampolineSize);
        return false;
    }
    __builtin___clear_cache(reinterpret_cast<char*>(trampoline),
                            reinterpret_cast<char*>(trampoline + kTrampolineSize));

    if (!makeWritable(target, kPatchSize)) {
        snprintf(error, errorLen, "mprotect target failed");
        munmap(trampoline, kTrampolineSize);
        return false;
    }

    PatchRecord record{};
    record.target = target;
    memcpy(record.original, target, kPatchSize);
    g_patches[target] = record;

    uint32_t patch[4];
    patch[0] = 0x58000051u;
    patch[1] = 0xD61F0220u;
    const uint64_t dest = reinterpret_cast<uintptr_t>(replacement);
    memcpy(&patch[2], &dest, sizeof(dest));
    memcpy(target, patch, kPatchSize);
    __builtin___clear_cache(reinterpret_cast<char*>(target),
                            reinterpret_cast<char*>(target) + kPatchSize);

    if (original != nullptr) *original = trampoline;
    LOGI("hooked %p -> %p (trampoline %p)", target, replacement, trampoline);
    return true;
}

}  // namespace cortex::hook
