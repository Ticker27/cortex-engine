#include "vcore_abi.h"

#include <cstdlib>
#include <cstring>
#include <unistd.h>

#include "io_policy.h"
#include "syscall_hooks.h"

// Exported C ABI functions for Dart FFI and other native consumers.

extern "C" {

void vcore_add_io_rule(const char* from, const char* to, int uid, int flags) {
    if (from == nullptr || to == nullptr) return;
    cortex::io::add(from, to, uid, flags);
}

const char* vcore_translate_path(const char* path) {
    if (path == nullptr) return nullptr;
    const std::string out = cortex::io::translate(path, static_cast<int>(getuid()));
    // Return a newly allocated string; caller must free().
    char* result = static_cast<char*>(malloc(out.size() + 1));
    if (result == nullptr) return nullptr;
    memcpy(result, out.c_str(), out.size());
    result[out.size()] = '\0';
    return result;
}

int vcore_io_rule_count() {
    return static_cast<int>(cortex::io::size());
}

void vcore_clear_io_rules() {
    cortex::io::clear();
}

bool vcore_install_syscall_hooks() {
    return cortex::syscall::installAll();
}

int vcore_hook_count() {
    return cortex::syscall::installedCount();
}

bool vcore_is_managed_path(const char* path) {
    if (path == nullptr) return false;
    return cortex::io::isManaged(path, static_cast<int>(getuid()));
}

}  // extern "C"
