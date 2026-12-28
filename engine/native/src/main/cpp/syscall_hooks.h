#pragma once

namespace cortex::syscall {

/**
 * Install inline hooks for the libc syscall wrappers the IO policy enforces:
 * `openat`, `open`, `open64`, `faccessat`, `mkdirat` and `statx`.
 *
 * Shared by the JNI bridge (`Native.installHooks()`) and the Dart-FFI surface
 * (`vcore_install_syscall_hooks`), so both entry points patch exactly the same
 * set — the previous copy in `vcore_abi.cpp` referenced hook functions that
 * only existed inside `jni_bridge.cpp`'s anonymous namespace and called
 * `installInline` with the wrong arity, which broke the native build.
 *
 * @return true when at least one hook landed; failures are logged per syscall.
 */
bool installAll();

}  // namespace cortex::syscall
