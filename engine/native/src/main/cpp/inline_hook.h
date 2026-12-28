#pragma once

#include <cstddef>

namespace cortex::hook {

/**
 * Patch the first 16 bytes of [target] with an absolute branch to
 * [replacement], and hand back a trampoline that resumes the original.
 *
 * arm64 only. The prologue is copied instruction by instruction and every
 * PC-relative instruction is relocated; anything the relocator does not
 * understand makes the call fail instead of silently emitting a trampoline that
 * jumps to the wrong address.
 *
 * Handled forms (the ones that appear in libc syscall stubs):
 *   adrp Rd, page          -> ldr Rd, <absolute page>
 *   ldr  Wt|Xt, literal    -> ldr  Wt|Xt, <absolute literal>   (opc preserved)
 *   ldrsw Xt, literal      -> ldrsw Xt, <absolute literal>
 * Anything else PC-relative (adr, cbz/tbz, b/bl) is refused.
 *
 * @return true on success; *original receives the trampoline entry.
 */
bool installInline(void* target, void* replacement, void** original, char* error, size_t errorLen);

/**
 * Restore the bytes saved by [installInline]. @return true when [target] was
 * patched and has been restored.
 */
bool uninstallInline(void* target);

/** True when [target] already carries the patch emitted by installInline. */
bool isPatched(const void* target);

/** Number of live patches; used by diagnostics. */
size_t patchCount();

}  // namespace cortex::hook
