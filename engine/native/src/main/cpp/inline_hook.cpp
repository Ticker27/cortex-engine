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
constexpr int kInsnCount = 4;
constexpr int64_t kLiteralRange = 1048576;  // imm19 is a signed word offset

struct PatchRecord {
    void* target;
    uint8_t original[kPatchSize];
};

std::mutex g_mutex;
std::map<void*, PatchRecord> g_patches;

bool isAdrp(uint32_t insn) { return (insn & 0x9F000000u) == 0x90000000u; }
bool isBranch(uint32_t insn) { return (insn & 0x7C000000u) == 0x14000000u; }

/**
 * Integer LDR literal, i.e. `opc 011 V=0 00 imm19 Rt`.
 * opc 00 = LDR Wt, 01 = LDR Xt, 10 = LDRSW Xt. FP/SIMD and prefetch forms are
 * rejected: rewriting those as an integer load would corrupt the prologue.
 */
bool isLdrLiteral(uint32_t insn, uint32_t* opcOut) {
    if ((insn & 0x3B000000u) != 0x18000000u) return false;
    if (opcOut != nullptr) *opcOut = (insn >> 30) & 3u;
    return (insn & 0x04000000u) == 0 && ((insn >> 30) & 3u) != 3u;
}

/** ADR / CBZ / TBZ: copying them verbatim would compute the wrong address. */
bool isOtherPcRelative(uint32_t insn) {
    return (insn & 0x1F000000u) == 0x10000000u ||  // ADR
           (insn & 0x7E000000u) == 0x34000000u ||  // CBZ
           (insn & 0x7E000000u) == 0x36000000u;    // TBZ
}

/** ADRP Rd, label — absolute address of the page it computes. */
uint64_t adrpTarget(uint32_t insn, uintptr_t pc) {
    const int64_t immlo = (insn >> 29) & 0x3;
    const int64_t immhi = (insn >> 5) & 0x7FFFF;
    int64_t imm = (immhi << 2) | immlo;
    if (imm & (1LL << 20)) imm -= (1LL << 21);
    return (pc & ~0xFFFull) + (static_cast<uint64_t>(imm) << 12);
}

uint32_t regOf(uint32_t insn) { return insn & 0x1Fu; }

bool setError(char* error, size_t errorLen, const char* message) {
    snprintf(error, errorLen, "%s", message);
    return false;
}

void emitAbsoluteBranch(uint32_t* out, uint64_t dest) {
    // LDR x17, #8 ; BR x17 ; .quad dest
    out[0] = 0x58000051u;
    out[1] = 0xD61F0220u;
    memcpy(out + 2, &dest, sizeof(dest));
}

bool protect(void* address, size_t len, int prot) {
    const long pageSize = sysconf(_SC_PAGESIZE);
    if (pageSize <= 0) return false;
    const uintptr_t start = reinterpret_cast<uintptr_t>(address) & ~(static_cast<uintptr_t>(pageSize) - 1);
    const uintptr_t end = (reinterpret_cast<uintptr_t>(address) + len + pageSize - 1) &
                          ~(static_cast<uintptr_t>(pageSize) - 1);
    return mprotect(reinterpret_cast<void*>(start), end - start, prot) == 0;
}

/**
 * Copies the first [kInsnCount] instructions into [tramp], rewriting PC-relative
 * ones so they compute the same addresses from their new location, and appends
 * an absolute branch back to the instruction after the patch.
 */
bool buildTrampoline(void* target, uint8_t* tramp, char* error, size_t errorLen) {
    const auto* src = static_cast<const uint32_t*>(target);
    auto* out = reinterpret_cast<uint32_t*>(tramp);

    uint64_t literals[kInsnCount];
    uint32_t literalOpc[kInsnCount];
    int placeholder[kInsnCount];
    int literalCount = 0;
    int outCount = 0;

    for (int i = 0; i < kInsnCount; ++i) {
        const uint32_t insn = src[i];
        const uintptr_t pc = reinterpret_cast<uintptr_t>(target) + static_cast<uintptr_t>(i) * 4;

        if (isBranch(insn)) {
            return setError(error, errorLen, "branch in prologue");
        }

        if (isAdrp(insn)) {
            literals[literalCount] = adrpTarget(insn, pc);
            literalOpc[literalCount] = 1;  // adrp computes a 64-bit address
            placeholder[literalCount] = outCount;
            literalCount++;
            out[outCount++] = 0;
            continue;
        }

        uint32_t opc = 0;
        if (isLdrLiteral(insn, &opc)) {
            const int64_t imm = (insn >> 5) & 0x7FFFF;
            literals[literalCount] = pc + static_cast<uint64_t>(imm) * 4;
            literalOpc[literalCount] = opc;
            placeholder[literalCount] = outCount;
            literalCount++;
            out[outCount++] = 0;
            continue;
        }

        if (isOtherPcRelative(insn)) {
            char message[64];
            snprintf(message, sizeof(message), "unsupported pc-relative insn 0x%08x", insn);
            return setError(error, errorLen, message);
        }

        out[outCount++] = insn;
    }

    const uint64_t resume = reinterpret_cast<uintptr_t>(target) + kPatchSize;
    emitAbsoluteBranch(out + outCount, resume);
    outCount += 4;

    // The literal pool follows the code; patch the placeholders now that the
    // distance is known. The offset is a signed 19-bit word count (±1 MiB).
    for (int i = 0; i < literalCount; ++i) {
        const int64_t offsetBytes =
            static_cast<int64_t>(outCount + i) * 4 - static_cast<int64_t>(placeholder[i]) * 4;
        if (offsetBytes % 4 != 0 ||
            offsetBytes < -kLiteralRange || offsetBytes > kLiteralRange - 4) {
            return setError(error, errorLen, "literal pool out of range");
        }
        const uint32_t imm19 = static_cast<uint32_t>((offsetBytes / 4) & 0x7FFFF);
        out[placeholder[i]] = 0x18000000u | (literalOpc[i] << 30) | (imm19 << 5) |
                              regOf(src[placeholder[i]]);
    }

    memcpy(out + outCount, literals, static_cast<size_t>(literalCount) * sizeof(uint64_t));
    return true;
}

}  // namespace

bool installInline(void* target, void* replacement, void** original, char* error, size_t errorLen) {
#if !defined(__aarch64__)
    return setError(error, errorLen, "inline hook is arm64 only");
#else
    if (target == nullptr || replacement == nullptr) {
        return setError(error, errorLen, "null target or replacement");
    }

    std::lock_guard lock(g_mutex);
    if (isPatched(target)) {
        return setError(error, errorLen, "already patched");
    }

    auto* trampoline = static_cast<uint8_t*>(
        mmap(nullptr, kTrampolineSize, PROT_READ | PROT_WRITE | PROT_EXEC,
             MAP_PRIVATE | MAP_ANONYMOUS, -1, 0));
    if (reinterpret_cast<void*>(trampoline) == MAP_FAILED) {
        return setError(error, errorLen, "mmap trampoline failed");
    }
    memset(trampoline, 0, kTrampolineSize);

    if (!buildTrampoline(target, trampoline, error, errorLen)) {
        munmap(trampoline, kTrampolineSize);
        return false;
    }
    __builtin___clear_cache(reinterpret_cast<char*>(trampoline),
                            reinterpret_cast<char*>(trampoline + kTrampolineSize));

    if (!protect(target, kPatchSize, PROT_READ | PROT_WRITE | PROT_EXEC)) {
        munmap(trampoline, kTrampolineSize);
        return setError(error, errorLen, "mprotect target failed");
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

    // Restore the page to RX: leaving libc code writable is a needless risk.
    protect(target, kPatchSize, PROT_READ | PROT_EXEC);
    __builtin___clear_cache(reinterpret_cast<char*>(target),
                            reinterpret_cast<char*>(target) + kPatchSize);

    if (original != nullptr) *original = trampoline;
    LOGI("hooked %p -> %p (trampoline %p)", target, replacement, trampoline);
    return true;
#endif
}

bool uninstallInline(void* target) {
    std::lock_guard lock(g_mutex);
    auto it = g_patches.find(target);
    if (it == g_patches.end()) return false;

    protect(target, kPatchSize, PROT_READ | PROT_WRITE | PROT_EXEC);
    memcpy(target, it->second.original, kPatchSize);
    protect(target, kPatchSize, PROT_READ | PROT_EXEC);
    __builtin___clear_cache(reinterpret_cast<char*>(target),
                            reinterpret_cast<char*>(target) + kPatchSize);

    g_patches.erase(it);
    LOGI("unhooked %p", target);
    return true;
}

bool isPatched(const void* target) {
    if (target == nullptr) return false;
    const auto* code = static_cast<const uint32_t*>(target);
    return code[0] == 0x58000051u && code[1] == 0xD61F0220u;
}

size_t patchCount() {
    std::lock_guard lock(g_mutex);
    return g_patches.size();
}

}  // namespace cortex::hook
