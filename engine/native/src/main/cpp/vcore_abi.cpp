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

// ---- io policy ----------------------------------------------------------

void vcore_add_io_rule(const char* from, const char* to, int uid, int flags) {
    if (from == nullptr || to == nullptr) return;
    cortex::io::add(from, to, uid, flags);
}

char* vcore_translate_path(const char* path) {
    if (path == nullptr) return nullptr;
    // Translate with uid = -1 (applies to every process).
    const std::string& result = cortex::io::translate(path, -1);
    return copyOut(result);
}

int vcore_io_rule_count(void) {
    return cortex::io::size();
}

void vcore_clear_io_rules(void) {
    cortex::io::clear();
}

// ---- syscall hooks ------------------------------------------------------

int vcore_install_hooks(void) {
    return cortex::syscall_hooks::install() ? 1 : 0;
}

int vcore_hook_count(void) {
    // The hook count is exposed by the syscall_hooks module. When hooks are
    // not installed, the count is 0.
    // We use the isInstalled flag as the count indicator since the
    // syscall_hooks module does not expose a count directly.
    return cortex::syscall_hooks::isInstalled() ? 1 : 0;
}

int vcore_is_managed_path(const char* path) {
    if (path == nullptr) return 0;
    return cortex::io::isManaged(path, -1) ? 1 : 0;
}
