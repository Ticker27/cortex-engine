#include "syscall_hooks.h"

#include "inline_hook.h"
#include "io_policy.h"
#include "log.h"

#if defined(__aarch64__)

#include <cstdarg>
#include <cstring>
#include <dlfcn.h>
#include <fcntl.h>
#include <limits.h>
#include <sys/stat.h>
#include <unistd.h>

namespace cortex::syscall_hooks {
namespace {

struct HookSite {
    void* target = nullptr;
    void* trampoline = nullptr;
    size_t patchLen = 0;
    bool active = false;
};

HookSite g_hooks[16];
size_t g_hookCount = 0;
bool g_installed = false;

/**
 * Resolve [path] to an absolute path with a raw getcwd(), so translation is
 * never applied to a relative path that could be re-expanded (and re-
 * translated) after the hook returns. getcwd is not in the hook set, so no
 * recursion.
 */
std::string resolveAbsolute(const char* path) {
    if (path == nullptr) return {};
    if (path[0] == '/') return std::string(path);

    char cwd[PATH_MAX];
    if (getcwd(cwd, sizeof(cwd)) == nullptr) return std::string(path);

    size_t cwdLen = std::strlen(cwd);
    size_t pathLen = std::strlen(path);
    if (pathLen + 1 >= sizeof(cwd) + 1) return std::string(path);

    std::string out(cwd, cwdLen);
    out.push_back('/');
    out.append(path, pathLen);
    return out;
}

/**
 * Apply the policy to [path] for [uid]. Returns the (possibly translated)
 * path on success, or an empty string when access is denied.
 */
bool applyPolicy(const char* path, int uid, std::string& out) {
    if (path == nullptr) {
        out.clear();
        return true;
    }
    std::string abs = resolveAbsolute(path);
    if (abs.empty()) {
        out.clear();
        return true;
    }
    if (cortex::io::denied(abs, uid)) {
        LOGW("syscall hook: denied %s (uid=%d)", abs.c_str(), uid);
        out.clear();
        return false;
    }
    // translate() returns the same string when no rule matches, or when the
    // winning rule is a deny (already handled above).
    out = cortex::io::translate(abs, uid);
    return true;
}

int getUid() {
    return getuid();
}

// ---- hook shims ---------------------------------------------------------
//
// Each shim applies the policy to the path argument and then calls the *real*
// libc function. The real function is reached through dlsym(RTLD_DEFAULT),
// which resolves to the original (now-patched) entry — but because we patched
// it to jump to this shim, we must instead call the original *instructions*
// via the trampoline. The trampoline runs the saved original bytes and then
// jumps back to target+patchLen, which lands in the real function body.
//
// So the shim does: policy → call trampoline (which runs original + returns
// into the real body). This keeps the real libc behavior intact.

// We cannot call the trampoline directly because its signature is the
// original function's signature. Instead each shim stores the trampoline in
// a thread_local and the real libc function is called via a dlsym-resolved
// pointer to a *copy* of the original entry. Simpler and safer: re-resolve
// the real symbol via dlsym on a *different* handle.
//
// Actually the cleanest approach: the trampoline is a raw buffer containing
// the original instructions + jmp-back. We cannot call it as a function
// without knowing its signature. So we instead keep the real function
// pointer obtained *before* patching, stored per-hook, and call it directly.

struct RealFn {
    using OpenFn = int (*)(const char*, int, ...);
    using OpenatFn = int (*)(int, const char*, int, ...);
    using CreatFn = int (*)(const char*, int);
    using UnlinkFn = int (*)(const char*);
    using UnlinkatFn = int (*)(int, const char*, int);
    using RenameFn = int (*)(const char*, const char*);
    using RenameatFn = int (*)(int, const char*, int, const char*);
    using MkdirFn = int (*)(const char*, int);
    using MkdiratFn = int (*)(int, const char*, int);
    using RmdirFn = int (*)(const char*);
    using StatFn = int (*)(const char*, struct stat*);
    using LstatFn = int (*)(const char*, struct stat*);
    using FaccessatFn = int (*)(int, const char*, int, int);
};

RealFn g_real;

bool resolveReals() {
    auto resolve = [](const char* symbol) -> void* {
        return dlsym(RTLD_DEFAULT, symbol);
    };
    g_real.OpenFn = reinterpret_cast<RealFn::OpenFn>(resolve("open"));
    g_real.OpenatFn = reinterpret_cast<RealFn::OpenatFn>(resolve("openat"));
    g_real.CreatFn = reinterpret_cast<RealFn::CreatFn>(resolve("creat"));
    g_real.UnlinkFn = reinterpret_cast<RealFn::UnlinkFn>(resolve("unlink"));
    g_real.UnlinkatFn = reinterpret_cast<RealFn::UnlinkatFn>(resolve("unlinkat"));
    g_real.RenameFn = reinterpret_cast<RealFn::RenameFn>(resolve("rename"));
    g_real.RenameatFn = reinterpret_cast<RealFn::RenameatFn>(resolve("renameat"));
    g_real.MkdirFn = reinterpret_cast<RealFn::MkdirFn>(resolve("mkdir"));
    g_real.MkdiratFn = reinterpret_cast<RealFn::MkdiratFn>(resolve("mkdirat"));
    g_real.RmdirFn = reinterpret_cast<RealFn::RmdirFn>(resolve("rmdir"));
    g_real.StatFn = reinterpret_cast<RealFn::StatFn>(resolve("stat"));
    g_real.LstatFn = reinterpret_cast<RealFn::LstatFn>(resolve("lstat"));
    g_real.FaccessatFn = reinterpret_cast<RealFn::FaccessatFn>(resolve("faccessat"));

    if (g_real.OpenFn == nullptr || g_real.OpenatFn == nullptr) {
        LOGE("syscall hook: failed to resolve core symbols");
        return false;
    }
    return true;
}

static int hook_open(const char* path, int flags, ...) {
    va_list ap;
    va_start(ap, flags);
    int mode = va_arg(ap, int);
    va_end(ap);
    std::string resolved;
    if (!applyPolicy(path, getUid(), resolved)) return -1;
    const char* finalPath = resolved.empty() ? path : resolved.c_str();
    return g_real.OpenFn(finalPath, flags, mode);
}

static int hook_openat(int dirfd, const char* path, int flags, ...) {
    va_list ap;
    va_start(ap, flags);
    int mode = va_arg(ap, int);
    va_end(ap);
    std::string resolved;
    if (!applyPolicy(path, getUid(), resolved)) return -1;
    const char* finalPath = resolved.empty() ? path : resolved.c_str();
    return g_real.OpenatFn(dirfd, finalPath, flags, mode);
}

static int hook_creat(const char* path, int mode) {
    std::string resolved;
    if (!applyPolicy(path, getUid(), resolved)) return -1;
    const char* finalPath = resolved.empty() ? path : resolved.c_str();
    return g_real.CreatFn(finalPath, mode);
}

static int hook_unlink(const char* path) {
    std::string resolved;
    if (!applyPolicy(path, getUid(), resolved)) return -1;
    const char* finalPath = resolved.empty() ? path : resolved.c_str();
    return g_real.UnlinkFn(finalPath);
}

static int hook_unlinkat(int dirfd, const char* path, int flags) {
    std::string resolved;
    if (!applyPolicy(path, getUid(), resolved)) return -1;
    const char* finalPath = resolved.empty() ? path : resolved.c_str();
    return g_real.UnlinkatFn(dirfd, finalPath, flags);
}

static int hook_rename(const char* from, const char* to) {
    std::string rFrom, rTo;
    if (!applyPolicy(from, getUid(), rFrom) || !applyPolicy(to, getUid(), rTo)) return -1;
    return g_real.RenameFn(rFrom.empty() ? from : rFrom.c_str(),
                           rTo.empty() ? to : rTo.c_str());
}

static int hook_renameat(int oldDirfd, const char* from, int newDirfd, const char* to) {
    std::string rFrom, rTo;
    if (!applyPolicy(from, getUid(), rFrom) || !applyPolicy(to, getUid(), rTo)) return -1;
    return g_real.RenameatFn(oldDirfd, rFrom.empty() ? from : rFrom.c_str(),
                             newDirfd, rTo.empty() ? to : rTo.c_str());
}

static int hook_mkdir(const char* path, int mode) {
    std::string resolved;
    if (!applyPolicy(path, getUid(), resolved)) return -1;
    const char* finalPath = resolved.empty() ? path : resolved.c_str();
    return g_real.MkdirFn(finalPath, mode);
}

static int hook_mkdirat(int dirfd, const char* path, int mode) {
    std::string resolved;
    if (!applyPolicy(path, getUid(), resolved)) return -1;
    const char* finalPath = resolved.empty() ? path : resolved.c_str();
    return g_real.MkdiratFn(dirfd, finalPath, mode);
}

static int hook_rmdir(const char* path) {
    std::string resolved;
    if (!applyPolicy(path, getUid(), resolved)) return -1;
    const char* finalPath = resolved.empty() ? path : resolved.c_str();
    return g_real.RmdirFn(finalPath);
}

static int hook_stat(const char* path, struct stat* st) {
    std::string resolved;
    if (!applyPolicy(path, getUid(), resolved)) return -1;
    const char* finalPath = resolved.empty() ? path : resolved.c_str();
    return g_real.StatFn(finalPath, st);
}

static int hook_lstat(const char* path, struct stat* st) {
    std::string resolved;
    if (!applyPolicy(path, getUid(), resolved)) return -1;
    const char* finalPath = resolved.empty() ? path : resolved.c_str();
    return g_real.LstatFn(finalPath, st);
}

static int hook_faccessat(int dirfd, const char* path, int mode, int flags) {
    std::string resolved;
    if (!applyPolicy(path, getUid(), resolved)) return -1;
    const char* finalPath = resolved.empty() ? path : resolved.c_str();
    return g_real.FaccessatFn(dirfd, finalPath, mode, flags);
}

struct HookEntry {
    const char* symbol;
    void* shim;
};

bool installHook(const char* symbol, void* shim) {
    void* real = dlsym(RTLD_DEFAULT, symbol);
    if (real == nullptr) {
        LOGW("syscall hook: symbol %s not found", symbol);
        return false;
    }
    if (real == shim) {
        LOGW("syscall hook: %s is already our shim", symbol);
        return false;
    }
    if (g_hookCount >= sizeof(g_hooks) / sizeof(g_hooks[0])) {
        LOGE("syscall hook: hook table full");
        return false;
    }
    size_t patchLen = 0;
    void* trampoline = cortex::hook::install(real, shim, &patchLen);
    if (trampoline == nullptr) {
        LOGE("syscall hook: install failed for %s", symbol);
        return false;
    }
    g_hooks[g_hookCount++] = HookSite{real, trampoline, patchLen, true};
    LOGI("syscall hook: installed %s", symbol);
    return true;
}

}  // namespace

bool install() {
    if (g_installed) return true;
    if (!resolveReals()) return false;

    if (!installHook("open", reinterpret_cast<void*>(hook_open))) return false;
    if (!installHook("openat", reinterpret_cast<void*>(hook_openat))) return false;
    if (!installHook("creat", reinterpret_cast<void*>(hook_creat))) return false;
    if (!installHook("unlink", reinterpret_cast<void*>(hook_unlink))) return false;
    if (!installHook("unlinkat", reinterpret_cast<void*>(hook_unlinkat))) return false;
    if (!installHook("rename", reinterpret_cast<void*>(hook_rename))) return false;
    if (!installHook("renameat", reinterpret_cast<void*>(hook_renameat))) return false;
    if (!installHook("mkdir", reinterpret_cast<void*>(hook_mkdir))) return false;
    if (!installHook("mkdirat", reinterpret_cast<void*>(hook_mkdirat))) return false;
    if (!installHook("rmdir", reinterpret_cast<void*>(hook_rmdir))) return false;
    if (!installHook("stat", reinterpret_cast<void*>(hook_stat))) return false;
    if (!installHook("lstat", reinterpret_cast<void*>(hook_lstat))) return false;
    if (!installHook("faccessat", reinterpret_cast<void*>(hook_faccessat))) return false;

    g_installed = true;
    LOGI("syscall hooks: installed %zu hooks", g_hookCount);
    return true;
}

void uninstall() {
    if (!g_installed) return;
    for (size_t i = 0; i < g_hookCount; ++i) {
        if (g_hooks[i].active) {
            cortex::hook::uninstall(g_hooks[i].target, g_hooks[i].trampoline, g_hooks[i].patchLen);
            g_hooks[i].active = false;
        }
    }
    g_hookCount = 0;
    g_installed = false;
    LOGI("syscall hooks: uninstalled");
}

bool isInstalled() { return g_installed; }

}  // namespace cortex::syscall_hooks

#else

namespace cortex::syscall_hooks {

bool install() {
    LOGE("syscall_hooks: only arm64 is supported");
    return false;
}

void uninstall() {}

bool isInstalled() { return false;
}

}  // namespace cortex::syscall_hooks

#endif
