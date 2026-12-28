#pragma once

#include <cstddef>

namespace cortex::hook {

/**
 * Minimal inline hook: swaps the first few bytes of [target] with a trampoline
 * that jumps to [detour]. The original instructions are relocated into a heap
 * stub that finishes with a 5-byte `jmp` back to [target] + patchLen.
 *
 * Constraints:
 *  - The target must be a function entry reachable at runtime (resolved via
 *    dlopen / exported symbol), never a random address.
 *  - `patchLen` must be large enough to hold a JMP instruction. On arm64 the
 *    long branch covers the entire range we need, so one patch suffices.
 *  - One-shot: re-hooking the same target without reversing is undefined.
 */

/**
 * Patch [target] to call [detour].
 *
 * @return the trampoline (original instructions + jmp-back), or nullptr on
 *         failure. Callers must keep the trampoline alive for as long as any
 *         callee may run it.
 */
void* install(void* target, void* detour, size_t* patchLen);

/** Restore [target] to its pre-[install] body. */
void uninstall(void* target, void* trampoline, size_t patchLen);

}  // namespace cortex::hook
