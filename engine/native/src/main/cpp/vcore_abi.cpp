#include "vcore_abi.h"

#include "io_policy.h"
#include "log.h"
#include "syscall_hooks.h"

#include <cstdlib>
#include <cstring>
#include <new>
#include <string>

// ---- memory -------------------------------------------------------------

void vcore_free(char* str) {
    if (str != nullptr) {
        std::free(str);
    }
}

namespace {

// Copies a std::string into a malloc'd C string that vcore_free can release.
char* copyOut(const std::string& s) {
    char* out = static_cast<char*>(std::malloc(s.size() + 1));
    if (out == nullptr) return nullptr;
    std::memcpy(out, s.c_str(), s.size() + 1);
    return out;
}

}  // namespace

// ---- engine identity ---------------------------------------------------

const char* vcore_version(void) {
    return "vcore-1.0.0";
}

int vcore_is_initialized(void) {
    // The library is "initialized" once the JNI layer has loaded; from the
    // Dart side, the Flutter plugin calls vcore_install_hooks() to activate
    // the IO redirection. We treat the library as initialized as soon as it
    // is loaded, since the rule table and hook state are self-managing.
    return 1;
}

// ---- io policy ----------------------------------------------------------

int vcore_add_io_rule(const char* from, const char* to, int uid, int flags) {
    if (from == nullptr || to == nullptr) return -1;
    cortex::io::add(from, to, uid, flags);
    return 0;
}

int vcore_remove_io_rule(const char* from, int uid) {
    if (from == nullptr) return 0;
    return cortex::io::remove(from, uid) ? 1 : 0;
}

char* vcore_translate_path(const char* path, int uid) {
    if (path == nullptr) return nullptr;
    const std::string& result = cortex::io::translate(path, uid);
    return copyOut(result);
}

int vcore_is_denied(const char* path, int uid) {
    if (path == nullptr) return 0;
    return cortex::io::denied(path, uid) ? 1 : 0;
}

void vcore_clear_io_rules(void) {
    cortex::io::clear();
}

int vcore_io_rule_count(void) {
    return cortex::io::size();
}

// ---- syscall hooks ------------------------------------------------------

int vcore_install_hooks(void) {
    return cortex::syscall_hooks::install() ? 1 : 0;
}

void vcore_uninstall_hooks(void) {
    cortex::syscall_hooks::uninstall();
}

int vcore_is_hooks_installed(void) {
    return cortex::syscall_hooks::isInstalled() ? 1 : 0;
}
