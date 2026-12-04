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

constexpr size_t kPatchSize = 16;      // LDR x17, #8 ; BR x17 ; .quad target
constexpr size_t kTrampolineSize = 64;

struct PatchRecord {
    void* target;
    uint8_t original[kPatchSize];
};

std::mutex g_mutex;
std::map<void*, PatchRecord> g_patches;

bool isPcRelative(uint32_t insn) {
    // ADR / ADRP
    if ((insn & 0x1F000000u) == 0x10000000u) return true;
    // B / BL
    if ((insn & 0x7C000000u) == 0x14000000u) return true;
    // LDR (literal) / LDRSW literal / PRFM literal
    if ((insn & 0x3B000000u) == 0x18000000u) return true;
    return false;
}

bool makeWritable(void* address, size_t len) {
    const long pageSize = sysconf(_SC_PAGESIZE);
    if (pageSize <= 0) return false;
    const uintptr_t start = reinterpret_cast<uintptr_t>(address) & ~(static_cast<uintptr_t>(pageSize) - 1);
    const uintptr_t end = (reinterpret_cast<uintptr_t>(address) + len + pageSize - 1) &
                          ~(static_cast<uintptr_t>(pageSize) - 1);
    return mprotect(reinterpret_cast<void*>(start), end - start, PROT_READ | PROT_WRITE | PROT_EXEC) == 0;
}

}  // namespace

bool isPatched(const void* target) {
    const auto* code = static_cast<const uint32_t*>(target);
    return code != nullptr && code[0] == 0x58000051u && code[1] == 0xD61F0220u;
}

bool installInline(void* target, void* replacement, void** original, char* error, size_t errorLen) {
#if !defined(__aarch64__)
    // The trampoline below is arm64 machine code. On any other ABI, patching
    // would corrupt the target, so refuse instead of pretending it worked.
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

    const auto* insns = static_cast<const uint32_t*>(target);
    for (size_t i = 0; i < kPatchSize / 4; ++i) {
        if (isPcRelative(insns[i])) {
            snprintf(error, errorLen,
                     "prologue instruction %zu is PC-relative; needs a relocating hook engine",
                     i);
            return false;
        }
    }

    auto* trampoline = static_cast<uint8_t*>(
        mmap(nullptr, kTrampolineSize, PROT_READ | PROT_WRITE | PROT_EXEC,
             MAP_PRIVATE | MAP_ANONYMOUS, -1, 0));
    if (reinterpret_cast<void*>(trampoline) == MAP_FAILED) {
        snprintf(error, errorLen, "mmap trampoline failed");
        return false;
    }

    memcpy(trampoline, target, kPatchSize);
    // Absolute jump back to target + kPatchSize.
    const uintptr_t resume = reinterpret_cast<uintptr_t>(target) + kPatchSize;
    uint32_t* tail = reinterpret_cast<uint32_t*>(trampoline + kPatchSize);
    tail[0] = 0x58000051u;  // LDR x17, #8
    tail[1] = 0xD61F0220u;  // BR x17
    memcpy(trampoline + kPatchSize + 8, &resume, sizeof(resume));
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

    uint32_t patch[2];
    patch[0] = 0x58000051u;
    patch[1] = 0xD61F0220u;
    memcpy(target, patch, sizeof(patch));
    const uintptr_t dest = reinterpret_cast<uintptr_t>(replacement);
    memcpy(static_cast<uint8_t*>(target) + 8, &dest, sizeof(dest));
    __builtin___clear_cache(reinterpret_cast<char*>(target),
                            reinterpret_cast<char*>(target) + kPatchSize);

    if (original != nullptr) *original = trampoline;
    LOGI("inline hook %p -> %p (trampoline %p)", target, replacement, trampoline);
    return true;
}

}  // namespace cortex::hook
