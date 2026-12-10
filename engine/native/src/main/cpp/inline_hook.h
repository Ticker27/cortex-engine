#pragma once

#include <cstddef>

namespace cortex::hook {

/**
 * Patch the first 16 bytes of [target] with an absolute branch to
 * [replacement], and hand back a trampoline that resumes the original.
 *
 * arm64 only. The prologue is copied verbatim, so a target whose first four
 * instructions contain a PC-relative computation is refused instead of
 * silently executing garbage — [error] says which instruction blocked it.
 *
 * @return true on success; *original receives the trampoline entry.
 */
bool installInline(void* target, void* replacement, void** original, char* error, size_t errorLen);

/** True when [target] already carries the patch emitted by installInline. */
bool isPatched(const void* target);

/** True only when the existing absolute branch targets [replacement]. */
bool isPatched(const void* target, const void* replacement);

}  // namespace cortex::hook
