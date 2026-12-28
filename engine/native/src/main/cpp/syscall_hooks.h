#pragma once

namespace cortex::syscall {

/**
 * Install inline hooks for the libc path-bearing syscall wrappers the IO policy
 * enforces.
 *
 * Coverage is deliberately wider than the original six-syscall set: an
 * `unlink`/`rename`/`chmod` that bypasses the policy lets a guest delete or
 * rewrite files it was never mapped to, so every wrapper that takes a path is
 * hooked and every hook consults the deny table — not just the open family.
 *
 * Relative paths are resolved against their `dirfd` (or the cwd for
 * `AT_FDCWD`) *before* translation, using raw syscalls, so a guest cannot slip
 * a host path past the policy by leaving off the leading `/`.
 *
 * Shared by the JNI bridge (`Native.installHooks()`) and the Dart-FFI surface
 * (`vcore_install_syscall_hooks`), so both entry points patch the same set.
 *
 * @return true when every critical hook landed (openat, open, faccessat,
 *         mkdirat, unlinkat, renameat, statx).
 */
bool installAll();

/** Number of hooks currently patched; used by diagnostics and tests. */
int installedCount();

}  // namespace cortex::syscall
