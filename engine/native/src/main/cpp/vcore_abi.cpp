#include "vcore_abi.h"
#include "io_policy.h"

// Exported C ABI functions for Dart FFI and other native consumers.

extern "C" {

void vcore_add_io_rule(const char* from, const char* to, int uid, int flags) {
    if (from == nullptr || to == nullptr) return;
    cortex::io::add(from, to, uid, flags);
}

const char* vcore_translate_path(const char* path) {
    if (path == nullptr) return nullptr;
    std::string out = cortex::io::translate(path, static_cast<int>(getuid()));
    // Return a newly allocated string; caller must free().
    char* result = static_cast<char*>(malloc(out.size() + 1));
    if (result) {
        memcpy(result, out.c_str(), out.size());
        result[out.size()] = '\0';
    }
    return result;
}

int vcore_io_rule_count() {
    return static_cast<int>(cortex::io::size());
}

void vcore_clear_io_rules() {
    cortex::io::clear();
}

bool vcore_install_syscall_hooks() {
    // Reuse the same hook installation logic that the JNI bridge uses.
    // We'll simply call the inline_hook install functions for the desired syscalls.
    // This is a best‑effort installation; the function returns true if at least one hook succeeded.
    bool ok = false;
    // openat
    void* target_openat = dlsym(nullptr, "openat");
    if (target_openat) {
        void* original;
        ok |= cortex::hook::installInline(target_openat, reinterpret_cast<void*>(&cortex::hook::hook_openat), &original);
    }
    // open
    void* target_open = dlsym(nullptr, "open");
    if (target_open) {
        void* original;
        ok |= cortex::hook::installInline(target_open, reinterpret_cast<void*>(&cortex::hook::hook_open), &original);
    }
    // faccessat
    void* target_faccessat = dlsym(nullptr, "faccessat");
    if (target_faccessat) {
        void* original;
        ok |= cortex::hook::installInline(target_faccessat, reinterpret_cast<void*>(&cortex::hook::hook_faccessat), &original);
    }
    // mkdirat
    void* target_mkdirat = dlsym(nullptr, "mkdirat");
    if (target_mkdirat) {
        void* original;
        ok |= cortex::hook::installInline(target_mkdirat, reinterpret_cast<void*>(&cortex::hook::hook_mkdirat), &original);
    }
    // statx
    void* target_statx = dlsym(nullptr, "statx");
    if (target_statx) {
        void* original;
        ok |= cortex::hook::installInline(target_statx, reinterpret_cast<void*>(&cortex::hook::hook_statx), &original);
    }
    return ok;
}

} // extern "C"
