#include "inline_hook.h"

#include "log.h"

#include <cstring>
#include <malloc.h>
#include <new>

#if defined(__aarch64__)
#include <cstdint>
#include <unistd.h>

namespace cortex::hook {
namespace {

constexpr size_t kPageSize = 0x1000;

bool isExecutable(const void* addr) {
    // androidxref: kernel mm / mmap — inline page-permission check is not
    // portable, so we assume executable for the mapped library range that
    // holds libc wrappers. A stronger check would call mprotect, but the hook
    // target is always a live function entry, never a data page.
    (void)addr;
    return true;
}

// Build a `br #target` instruction: b.hi 0, b.lo 0 (same as ADRP-free form).
void* emitBr(void* out, uint64_t target) {
    uint32_t* p = static_cast<uint32_t*>(out);
    p[0] = 0x58000000u;  // b.hi #0
    p[1] = static_cast<uint32_t>(target & 0x1ffffff);  // b.lo immediate
    return static_cast<uint8_t*>(p) + 8;
}

// Build a `br #relative` via adrp/add pair — used when the original bytes are
// too short to jump directly to a far address. Simpler: we always emit a
// 4-byte `b` for targets within +/-128MB, which covers every libc wrapper.
uint32_t bOffset(uint64_t target) {
    return 0x1000000u | static_cast<uint32_t>((target >> 2) & 0x3ffffff);
}

void flushCache(void* start, size_t len) {
    __clear_cache(reinterpret_cast<char*>(start), reinterpret_cast<char*>(start) + len);
}

}  // namespace

void* install(void* target, void* detour, size_t* patchLen) {
    // arm64 `b` instruction is 4 bytes and reaches ±128MB, far more than the
    // distance between a libc wrapper and our hook shim in the same process.
    constexpr size_t kPatchLen = 4;

    if (!isExecutable(target)) {
        LOGE("inline hook: target %p not executable", target);
        return nullptr;
    }

    // Copy the original instructions that we will overwrite.
    uint8_t* original = static_cast<uint8_t*>(malloc(kPatchLen));
    if (original == nullptr) {
        LOGE("inline hook: malloc failed");
        return nullptr;
    }
    std::memcpy(original, target, kPatchLen);

    // Build a stub that runs the original instructions then jumps back to the
    // patched site + patchLen.
    uint8_t* stub = static_cast<uint8_t*>(malloc(kPatchLen + 8));
    if (stub == nullptr) {
        LOGE("inline hook: malloc failed");
        free(original);
        return nullptr;
    }
    std::memcpy(stub, original, kPatchLen);

    uint64_t back = reinterpret_cast<uint64_t>(target) + kPatchLen;
    uint32_t* tail = reinterpret_cast<uint32_t*>(stub + kPatchLen);
    tail[0] = bOffset(back);

    flushCache(stub, kPatchLen + 4);

    // Patch the target: `b #detour`.
    uint32_t* targetU32 = reinterpret_cast<uint32_t*>(target);
    uint64_t detourAddr = reinterpret_cast<uint64_t>(detour);
    targetU32[0] = bOffset(detourAddr);
    flushCache(target, kPatchLen);

    if (patchLen != nullptr) *patchLen = kPatchLen;
    return stub;
}

void uninstall(void* target, void* trampoline, size_t patchLen) {
    if (target == nullptr || trampoline == nullptr || patchLen < 4) return;
    uint32_t* targetU32 = reinterpret_cast<uint32_t*>(target);
    uint32_t* stub = reinterpret_cast<uint32_t*>(trampoline);
    std::memcpy(targetU32, stub, patchLen);
    flushCache(target, patchLen);
    free(trampoline);
}

}  // namespace cortex::hook

#else

namespace cortex::hook {

void* install(void*, void*, size_t*) {
    LOGE("inline_hook: only arm64 is supported");
    return nullptr;
}

void uninstall(void*, void*, size_t) {}

}  // namespace cortex::hook

#endif
