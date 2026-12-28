#include "syscall_hooks.h"

#include <cerrno>
#include <dlfcn.h>
#include <fcntl.h>
#include <stdarg.h>
#include <sys/stat.h>
#include <sys/syscall.h>
#include <unistd.h>

#include <cstring>
#include <string>

#include "inline_hook.h"
#include "io_policy.h"
#include "log.h"

namespace cortex::syscall {
namespace {

// Trampolines handed back by installInline; the hooks below only use them for
// the null-path fallbacks, but keeping them mirrors the JNI-side bookkeeping.
int (*g_orig_openat)(int, const char*, int, mode_t) = nullptr;
int (*g_orig_open)(const char*, int, ...) = nullptr;
int (*g_orig_faccessat)(int, const char*, int, int) = nullptr;
int (*g_orig_mkdirat)(int, const char*, mode_t) = nullptr;
int (*g_orig_statx)(int, const char*, int, unsigned int, void*) = nullptr;

std::string translateForCurrentUid(const char* path) {
    if (path == nullptr) return {};
    return cortex::io::translate(path, static_cast<int>(getuid()));
}

int hook_openat(int dirfd, const char* pathname, int flags, ...) {
    mode_t mode = 0;
    if (pathname != nullptr) {
        if ((flags & O_CREAT) != 0 || (flags & O_TMPFILE) != 0) {
            va_list ap;
            va_start(ap, flags);
            mode = static_cast<mode_t>(va_arg(ap, int));
            va_end(ap);
        }

        if (cortex::io::denied(pathname, static_cast<int>(getuid()))) {
            errno = EACCES;
            return -1;
        }

        const std::string translated = translateForCurrentUid(pathname);
        return static_cast<int>(::syscall(__NR_openat, dirfd, translated.c_str(), flags, mode));
    }
    return g_orig_openat != nullptr ? g_orig_openat(dirfd, pathname, flags, mode) : -1;
}

/**
 * libcore's FileOutputStream calls open(2), not openat(2). bionic's open() is a
 * separate wrapper, so hooking openat alone leaves every Java file write
 * untouched — which is exactly what the device log showed.
 */
int hook_open(const char* pathname, int flags, ...) {
    mode_t mode = 0;
    if (pathname == nullptr) return -1;
    if ((flags & O_CREAT) != 0 || (flags & O_TMPFILE) != 0) {
        va_list ap;
        va_start(ap, flags);
        mode = static_cast<mode_t>(va_arg(ap, int));
        va_end(ap);
    }
    if (cortex::io::denied(pathname, static_cast<int>(getuid()))) {
        errno = EACCES;
        return -1;
    }
    const std::string translated = translateForCurrentUid(pathname);
    return static_cast<int>(::syscall(__NR_openat, AT_FDCWD, translated.c_str(), flags, mode));
}

int hook_faccessat(int dirfd, const char* pathname, int mode, int flags) {
    if (pathname == nullptr) return -1;

    if (cortex::io::denied(pathname, static_cast<int>(getuid()))) {
        errno = EACCES;
        return -1;
    }

    const std::string translated = translateForCurrentUid(pathname);
    return static_cast<int>(::syscall(__NR_faccessat, dirfd, translated.c_str(), mode, flags));
}

int hook_mkdirat(int dirfd, const char* pathname, mode_t mode) {
    if (pathname == nullptr) return -1;
    const std::string translated = translateForCurrentUid(pathname);
    return static_cast<int>(::syscall(__NR_mkdirat, dirfd, translated.c_str(), mode));
}

int hook_statx(int dirfd, const char* pathname, int flags, unsigned int mask, void* buf) {
    if (pathname == nullptr) return -1;
    const std::string translated = translateForCurrentUid(pathname);
    return static_cast<int>(::syscall(__NR_statx, dirfd, translated.c_str(), flags, mask, buf));
}

void* resolve(const char* symbol) {
    void* handle = dlopen("libc.so", RTLD_NOW);
    if (handle == nullptr) return nullptr;
    void* addr = dlsym(handle, symbol);
    dlclose(handle);
    return addr;
}

bool installOne(const char* symbol, void* replacement, void** original) {
    void* target = resolve(symbol);
    if (target == nullptr) {
        LOGW("symbol %s not found", symbol);
        return false;
    }
    char error[160] = {0};
    if (!cortex::hook::installInline(target, replacement, original, error, sizeof(error))) {
        LOGE("hook %s failed: %s", symbol, error);
        return false;
    }
    return true;
}

}  // namespace

bool installAll() {
    bool ok = false;
    ok |= installOne("openat", reinterpret_cast<void*>(&hook_openat),
                     reinterpret_cast<void**>(&g_orig_openat));
    ok |= installOne("open", reinterpret_cast<void*>(&hook_open),
                     reinterpret_cast<void**>(&g_orig_open));
    ok |= installOne("open64", reinterpret_cast<void*>(&hook_open),
                     reinterpret_cast<void**>(&g_orig_open));
    ok |= installOne("faccessat", reinterpret_cast<void*>(&hook_faccessat),
                     reinterpret_cast<void**>(&g_orig_faccessat));
    ok |= installOne("mkdirat", reinterpret_cast<void*>(&hook_mkdirat),
                     reinterpret_cast<void**>(&g_orig_mkdirat));
    ok |= installOne("statx", reinterpret_cast<void*>(&hook_statx),
                     reinterpret_cast<void**>(&g_orig_statx));
    LOGI("syscall hooks: %s", ok ? "installed" : "none");
    return ok;
}

}  // namespace cortex::syscall
