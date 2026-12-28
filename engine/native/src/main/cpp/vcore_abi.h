#pragma once

// Exported C ABI functions that Dart (via dart:ffi) or other native code can call.
// These wrap the internal C++ IO policy and hook infrastructure.

#ifdef __cplusplus
extern "C" {
#endif

// Add a mapping rule: real path -> virtual path.
// uid = -1 means apply to all UIDs; flags may include kRecursive (1) or kDeny (2).
void vcore_add_io_rule(const char* from, const char* to, int uid, int flags);

// Translate a guest path using the current rule table.
// Returns a newly allocated UTF‑8 string that the caller must free with free().
const char* vcore_translate_path(const char* path);

// Return the number of rules currently stored.
int vcore_io_rule_count(void);

// Clear all stored rules.
void vcore_clear_io_rules(void);

// Install the syscall‑level hooks (openat, open, open64, faccessat, mkdirat, statx).
// Returns true if at least one hook was successfully patched.
bool vcore_install_syscall_hooks(void);

#ifdef __cplusplus
}
#endif
