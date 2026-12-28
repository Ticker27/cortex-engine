#pragma once

// Dart FFI surface for libengine.so.
//
// The host Flutter app loads this library through DynamicLibrary.open() and
// binds the `vcore_*` symbols. The ABI is deliberately small and stable: the
// Flutter side never sees JNI, only these C functions.
//
// All string parameters are UTF-8 NUL-terminated. String *returns* from
// `vcore_translate_path` are malloc'd and must be released by the caller with
// `vcore_free`.
//
// NOTE: this ABI is the single source of truth for the Dart bindings in
// `host/lib/vcore_ffi.dart`. If a function name or signature changes here,
// the Dart typedefs must be updated in the same commit.

#ifdef __cplusplus
extern "C" {
#endif

// ---- io policy ----------------------------------------------------------

/** Adds a path translation rule. */
void vcore_add_io_rule(const char* from, const char* to, int uid, int flags);

/** Translate [path] and return a malloc'd UTF-8 string. Caller frees with [vcore_free]. */
char* vcore_translate_path(const char* path);

/** Returns the number of active rules. */
int vcore_io_rule_count(void);

/** Clears every rule. */
void vcore_clear_io_rules(void);

// ---- syscall hooks ------------------------------------------------------

/** Installs the path-bearing syscall hooks. Returns 1 on success, 0 on failure. */
int vcore_install_hooks(void);

/** Returns the number of installed hooks (0 when not installed). */
int vcore_hook_count(void);

/** Returns 1 when [path] is covered by a non-deny rule (belongs to the sandbox). */
int vcore_is_managed_path(const char* path);

// ---- memory -------------------------------------------------------------

/** Frees a string returned by a vcore_* function. */
void vcore_free(char* str);

#ifdef __cplusplus
}
#endif
