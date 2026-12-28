#pragma once

// Dart FFI surface for libengine.so.
//
// The host Flutter app loads this library through DynamicLibrary.process() and
// binds the `vcore_*` symbols. The ABI is deliberately small and stable: the
// Flutter side never sees JNI, only these C functions.
//
// All strings returned are UTF-8 and must be released by the caller with
// vcore_free(). Callers must not free the pointer with `free()` directly.

#ifdef __cplusplus
extern "C" {
#endif

// ---- engine identity ---------------------------------------------------

/** Returns a static UTF-8 string describing the engine version. */
const char* vcore_version(void);

/** Returns 1 if the native library is initialized, 0 otherwise. */
int vcore_is_initialized(void);

// ---- io policy ----------------------------------------------------------

/** Adds a path translation rule. Returns 0 on success, non-zero on failure. */
int vcore_add_io_rule(const char* from, const char* to, int uid, int flags);

/** Removes a rule. Returns 1 if removed, 0 if not found. */
int vcore_remove_io_rule(const char* from, int uid);

/** Returns the translated path for [path] (UTF-8). Caller frees with vcore_free. */
char* vcore_translate_path(const char* path, int uid);

/** Returns 1 if [path] is denied, 0 otherwise. */
int vcore_is_denied(const char* path, int uid);

/** Clears every rule. */
void vcore_clear_io_rules(void);

/** Returns the number of active rules. */
int vcore_io_rule_count(void);

// ---- syscall hooks --------------------------------------------------------

/** Installs the path-bearing syscall hooks. Returns 1 on success, 0 on failure. */
int vcore_install_hooks(void);

/** Uninstalls the syscall hooks. */
void vcore_uninstall_hooks(void);

/** Returns 1 if the hooks are installed. */
int vcore_is_hooks_installed(void);

// ---- memory -------------------------------------------------------------

/** Frees a string returned by a vcore_* function. */
void vcore_free(char* str);

#ifdef __cplusplus
}
#endif
