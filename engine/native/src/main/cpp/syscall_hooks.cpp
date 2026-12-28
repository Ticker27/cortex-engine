#include "syscall_hooks.h"

#include <cerrno>
#include <cstdio>
#include <dlfcn.h>
#include <fcntl.h>
#include <limits.h>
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

// Trampolines handed back by installInline. Only openat's is used (the
// null-path fallback); the rest exist so a failed hook can be diagnosed.
int (*g_orig_openat)(int, const char*, int, ...) = nullptr;

// Scratch buffers for translated paths. Thread-local so a hooked libc call
// made from two threads cannot clobber each other.
thread_local std::string g_path;
thread_local std::string g_path2;

inline int uidNow() { return static_cast<int>(getuid()); }

/**
 * Resolve a possibly-relative path against [dirfd] using raw syscalls only —
 * never through the hooked wrappers, which would recurse.
 */
std::string resolveAt(int dirfd, const char* path) {
    if (path[0] == '/') return path;
    if (dirfd == AT_FDCWD) {
        char cwd[PATH_MAX];
        const long n = ::syscall(__NR_getcwd, cwd, sizeof(cwd));
        if (n > 0 && n < static_cast<long>(sizeof(cwd))) {
            cwd[n] = '\0';
            return std::string(cwd) + "/" + path;
        }
        return path;
    }
    char proc[32];
    snprintf(proc, sizeof(proc), "/proc/self/fd/%d", dirfd);
    char target[PATH_MAX];
    const long n = ::syscall(__NR_readlinkat, AT_FDCWD, proc, target, sizeof(target) - 1);
    if (n <= 0) return path;
    target[n] = '\0';
    // Deleted inodes are reported as "<path> (deleted)"; keep the path part.
    const char* marker = strstr(target, " (deleted)");
    std::string dir(target, marker ? static_cast<size_t>(marker - target) : static_cast<size_t>(n));
    if (dir.empty() || dir[0] != '/') return path;
    return dir + "/" + path;
}

/** Translate [path] against [dirfd]; result stays valid until the next call. */
const char* translateAt(int dirfd, const char* path) {
    g_path = cortex::io::translate(resolveAt(dirfd, path), uidNow());
    return g_path.c_str();
}

const char* translateAt2(int dirfd, const char* path) {
    g_path2 = cortex::io::translate(resolveAt(dirfd, path), uidNow());
    return g_path2.c_str();
}

bool deniedAt(int dirfd, const char* path) {
    return cortex::io::denied(resolveAt(dirfd, path), uidNow());
}

/** Restore errno on success: the translation above may have touched it. */
template <typename Fn>
int guarded(Fn fn) {
    const int saved = errno;
    const int rc = fn();
    if (rc >= 0) errno = saved;
    return rc;
}

// --- path-only wrappers -----------------------------------------------------

int hook_open(const char* pathname, int flags, ...) {
    if (pathname == nullptr) return -1;
    mode_t mode = 0;
    if ((flags & O_CREAT) != 0 || (flags & O_TMPFILE) != 0) {
        va_list ap;
        va_start(ap, flags);
        mode = static_cast<mode_t>(va_arg(ap, int));
        va_end(ap);
    }
    if (deniedAt(AT_FDCWD, pathname)) {
        errno = EACCES;
        return -1;
    }
    const char* translated = translateAt(AT_FDCWD, pathname);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_openat, AT_FDCWD, translated, flags, mode));
    });
}

int hook_creat(const char* pathname, mode_t mode) {
    if (pathname == nullptr) return -1;
    if (deniedAt(AT_FDCWD, pathname)) {
        errno = EACCES;
        return -1;
    }
    const char* translated = translateAt(AT_FDCWD, pathname);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_openat, AT_FDCWD, translated,
                                          O_CREAT | O_WRONLY | O_TRUNC, mode));
    });
}

int hook_mkdir(const char* pathname, mode_t mode) {
    if (pathname == nullptr) return -1;
    if (deniedAt(AT_FDCWD, pathname)) {
        errno = EACCES;
        return -1;
    }
    const char* translated = translateAt(AT_FDCWD, pathname);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_mkdirat, AT_FDCWD, translated, mode));
    });
}

int hook_unlink(const char* pathname) {
    if (pathname == nullptr) return -1;
    if (deniedAt(AT_FDCWD, pathname)) {
        errno = EACCES;
        return -1;
    }
    const char* translated = translateAt(AT_FDCWD, pathname);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_unlinkat, AT_FDCWD, translated, 0));
    });
}

int hook_rmdir(const char* pathname) {
    if (pathname == nullptr) return -1;
    if (deniedAt(AT_FDCWD, pathname)) {
        errno = EACCES;
        return -1;
    }
    const char* translated = translateAt(AT_FDCWD, pathname);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_unlinkat, AT_FDCWD, translated, AT_REMOVEDIR));
    });
}

int hook_rename(const char* oldpath, const char* newpath) {
    if (oldpath == nullptr || newpath == nullptr) return -1;
    if (deniedAt(AT_FDCWD, oldpath) || deniedAt(AT_FDCWD, newpath)) {
        errno = EACCES;
        return -1;
    }
    const char* o = translateAt(AT_FDCWD, oldpath);
    const char* n = translateAt2(AT_FDCWD, newpath);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_renameat, AT_FDCWD, o, AT_FDCWD, n));
    });
}

int hook_chmod(const char* pathname, mode_t mode) {
    if (pathname == nullptr) return -1;
    if (deniedAt(AT_FDCWD, pathname)) {
        errno = EACCES;
        return -1;
    }
    const char* translated = translateAt(AT_FDCWD, pathname);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_fchmodat, AT_FDCWD, translated, mode, 0));
    });
}

/**
 * arm64 has no `truncate` syscall (the generic table only carries the *at
 * forms), so the hook opens the translated path and truncates the descriptor.
 * Opening is also what the syscall itself does internally, so permissions and
 * denial semantics stay the same.
 */
int hook_truncate(const char* pathname, long length) {
    if (pathname == nullptr) return -1;
    if (deniedAt(AT_FDCWD, pathname)) {
        errno = EACCES;
        return -1;
    }
    const char* translated = translateAt(AT_FDCWD, pathname);
    const int fd = static_cast<int>(::syscall(__NR_openat, AT_FDCWD, translated, O_WRONLY));
    if (fd < 0) return -1;
    const int saved = errno;
    const int rc = static_cast<int>(::syscall(__NR_ftruncate, fd, length));
    ::syscall(__NR_close, fd);
    if (rc == 0) errno = saved;
    return rc;
}

int hook_access(const char* pathname, int mode) {
    if (pathname == nullptr) return -1;
    if (deniedAt(AT_FDCWD, pathname)) {
        errno = EACCES;
        return -1;
    }
    const char* translated = translateAt(AT_FDCWD, pathname);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_faccessat, AT_FDCWD, translated, mode, 0));
    });
}

int hook_readlink(const char* pathname, char* buf, size_t bufsiz) {
    if (pathname == nullptr) return -1;
    if (deniedAt(AT_FDCWD, pathname)) {
        errno = EACCES;
        return -1;
    }
    const char* translated = translateAt(AT_FDCWD, pathname);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_readlinkat, AT_FDCWD, translated, buf, bufsiz));
    });
}

int hook_symlink(const char* target, const char* linkpath) {
    if (target == nullptr || linkpath == nullptr) return -1;
    if (deniedAt(AT_FDCWD, target) || deniedAt(AT_FDCWD, linkpath)) {
        errno = EACCES;
        return -1;
    }
    const char* t = translateAt(AT_FDCWD, target);
    const char* l = translateAt2(AT_FDCWD, linkpath);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_symlinkat, t, AT_FDCWD, l));
    });
}

int hook_link(const char* oldpath, const char* newpath) {
    if (oldpath == nullptr || newpath == nullptr) return -1;
    if (deniedAt(AT_FDCWD, oldpath) || deniedAt(AT_FDCWD, newpath)) {
        errno = EACCES;
        return -1;
    }
    const char* o = translateAt(AT_FDCWD, oldpath);
    const char* n = translateAt2(AT_FDCWD, newpath);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_linkat, AT_FDCWD, o, AT_FDCWD, n, 0));
    });
}

int hook_stat(const char* pathname, void* buf) {
    if (pathname == nullptr) return -1;
    if (deniedAt(AT_FDCWD, pathname)) {
        errno = EACCES;
        return -1;
    }
    const char* translated = translateAt(AT_FDCWD, pathname);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_newfstatat, AT_FDCWD, translated, buf, 0));
    });
}

int hook_lstat(const char* pathname, void* buf) {
    if (pathname == nullptr) return -1;
    if (deniedAt(AT_FDCWD, pathname)) {
        errno = EACCES;
        return -1;
    }
    const char* translated = translateAt(AT_FDCWD, pathname);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_newfstatat, AT_FDCWD, translated, buf, AT_SYMLINK_NOFOLLOW));
    });
}

/**
 * exec is the one path-bearing syscall that translation alone cannot sandbox:
 * an unmapped host path passes through unchanged and the guest would run a
 * host binary. Only paths inside a mapped (non-deny) rule are allowed.
 */
int hook_execve(const char* pathname, char* const argv[], char* const envp[]) {
    if (pathname == nullptr) return -1;
    const std::string resolved = resolveAt(AT_FDCWD, pathname);
    if (cortex::io::denied(resolved, uidNow()) || !cortex::io::isManaged(resolved, uidNow())) {
        LOGW("exec blocked outside the sandbox: %s", pathname);
        errno = EACCES;
        return -1;
    }
    const char* translated = translateAt(AT_FDCWD, pathname);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_execve, translated, argv, envp));
    });
}

// --- dirfd + path wrappers --------------------------------------------------

int hook_openat(int dirfd, const char* pathname, int flags, ...) {
    if (pathname == nullptr) {
        return g_orig_openat != nullptr ? g_orig_openat(dirfd, pathname, flags, 0) : -1;
    }
    mode_t mode = 0;
    if ((flags & O_CREAT) != 0 || (flags & O_TMPFILE) != 0) {
        va_list ap;
        va_start(ap, flags);
        mode = static_cast<mode_t>(va_arg(ap, int));
        va_end(ap);
    }
    if (deniedAt(dirfd, pathname)) {
        errno = EACCES;
        return -1;
    }
    const char* translated = translateAt(dirfd, pathname);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_openat, dirfd, translated, flags, mode));
    });
}

int hook_faccessat(int dirfd, const char* pathname, int mode, int flags) {
    if (pathname == nullptr) return -1;
    if (deniedAt(dirfd, pathname)) {
        errno = EACCES;
        return -1;
    }
    const char* translated = translateAt(dirfd, pathname);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_faccessat, dirfd, translated, mode, flags));
    });
}

int hook_mkdirat(int dirfd, const char* pathname, mode_t mode) {
    if (pathname == nullptr) return -1;
    if (deniedAt(dirfd, pathname)) {
        errno = EACCES;
        return -1;
    }
    const char* translated = translateAt(dirfd, pathname);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_mkdirat, dirfd, translated, mode));
    });
}

int hook_unlinkat(int dirfd, const char* pathname, int flags) {
    if (pathname == nullptr) return -1;
    if (deniedAt(dirfd, pathname)) {
        errno = EACCES;
        return -1;
    }
    const char* translated = translateAt(dirfd, pathname);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_unlinkat, dirfd, translated, flags));
    });
}

int hook_renameat(int olddirfd, const char* oldpath, int newdirfd, const char* newpath) {
    if (oldpath == nullptr || newpath == nullptr) return -1;
    if (deniedAt(olddirfd, oldpath) || deniedAt(newdirfd, newpath)) {
        errno = EACCES;
        return -1;
    }
    const char* o = translateAt(olddirfd, oldpath);
    const char* n = translateAt2(newdirfd, newpath);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_renameat, olddirfd, o, newdirfd, n));
    });
}

int hook_renameat2(int olddirfd, const char* oldpath, int newdirfd, const char* newpath,
                   unsigned int flags) {
    if (oldpath == nullptr || newpath == nullptr) return -1;
    if (deniedAt(olddirfd, oldpath) || deniedAt(newdirfd, newpath)) {
        errno = EACCES;
        return -1;
    }
    const char* o = translateAt(olddirfd, oldpath);
    const char* n = translateAt2(newdirfd, newpath);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_renameat2, olddirfd, o, newdirfd, n, flags));
    });
}

int hook_fchmodat(int dirfd, const char* pathname, mode_t mode, int flags) {
    if (pathname == nullptr) return -1;
    if (deniedAt(dirfd, pathname)) {
        errno = EACCES;
        return -1;
    }
    const char* translated = translateAt(dirfd, pathname);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_fchmodat, dirfd, translated, mode, flags));
    });
}

int hook_statx(int dirfd, const char* pathname, int flags, unsigned int mask, void* buf) {
    if (pathname == nullptr) return -1;
    if (deniedAt(dirfd, pathname)) {
        errno = EACCES;
        return -1;
    }
    const char* translated = translateAt(dirfd, pathname);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_statx, dirfd, translated, flags, mask, buf));
    });
}

int hook_fstatat(int dirfd, const char* pathname, void* buf, int flags) {
    if (pathname == nullptr) return -1;
    if (deniedAt(dirfd, pathname)) {
        errno = EACCES;
        return -1;
    }
    const char* translated = translateAt(dirfd, pathname);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_newfstatat, dirfd, translated, buf, flags));
    });
}

int hook_readlinkat(int dirfd, const char* pathname, char* buf, size_t bufsiz) {
    if (pathname == nullptr) return -1;
    if (deniedAt(dirfd, pathname)) {
        errno = EACCES;
        return -1;
    }
    const char* translated = translateAt(dirfd, pathname);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_readlinkat, dirfd, translated, buf, bufsiz));
    });
}

int hook_symlinkat(const char* target, int newdirfd, const char* newpath) {
    if (target == nullptr || newpath == nullptr) return -1;
    if (deniedAt(AT_FDCWD, target) || deniedAt(newdirfd, newpath)) {
        errno = EACCES;
        return -1;
    }
    const char* t = translateAt(AT_FDCWD, target);
    const char* n = translateAt2(newdirfd, newpath);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_symlinkat, t, newdirfd, n));
    });
}

int hook_linkat(int olddirfd, const char* oldpath, int newdirfd, const char* newpath, int flags) {
    if (oldpath == nullptr || newpath == nullptr) return -1;
    if (deniedAt(olddirfd, oldpath) || deniedAt(newdirfd, newpath)) {
        errno = EACCES;
        return -1;
    }
    const char* o = translateAt(olddirfd, oldpath);
    const char* n = translateAt2(newdirfd, newpath);
    return guarded([&] {
        return static_cast<int>(::syscall(__NR_linkat, olddirfd, o, newdirfd, n, flags));
    });
}

// --- installation -----------------------------------------------------------

enum class HookStatus { Installed, AlreadyPatched, Failed };

void* g_libc = nullptr;
int g_installed = 0;

void* resolve(const char* symbol) {
    if (g_libc == nullptr) g_libc = dlopen("libc.so", RTLD_NOW);
    if (g_libc == nullptr) return nullptr;
    return dlsym(g_libc, symbol);
}

HookStatus installOne(const char* symbol, void* replacement, void** original, bool critical) {
    void* target = resolve(symbol);
    if (target == nullptr) {
        if (critical) LOGE("symbol %s not found", symbol);
        return HookStatus::Failed;
    }
    if (cortex::hook::isPatched(target)) {
        LOGD("symbol %s already patched", symbol);
        if (original != nullptr) *original = nullptr;
        return HookStatus::AlreadyPatched;
    }
    char error[160] = {0};
    if (!cortex::hook::installInline(target, replacement, original, error, sizeof(error))) {
        LOGE("hook %s failed: %s", symbol, error);
        return HookStatus::Failed;
    }
    g_installed++;
    return HookStatus::Installed;
}

struct HookSpec {
    const char* symbol;
    void* replacement;
    void** original;
    bool critical;
};

}  // namespace

bool installAll() {
    // void** slots: only openat's trampoline is retained for the null-path path.
    void* unused = nullptr;
    const HookSpec specs[] = {
        {"openat", reinterpret_cast<void*>(&hook_openat), reinterpret_cast<void**>(&g_orig_openat), true},
        {"open", reinterpret_cast<void*>(&hook_open), &unused, true},
        {"open64", reinterpret_cast<void*>(&hook_open), &unused, false},
        {"creat", reinterpret_cast<void*>(&hook_creat), &unused, false},
        {"faccessat", reinterpret_cast<void*>(&hook_faccessat), &unused, true},
        {"faccessat2", reinterpret_cast<void*>(&hook_faccessat), &unused, false},
        {"mkdirat", reinterpret_cast<void*>(&hook_mkdirat), &unused, true},
        {"mkdir", reinterpret_cast<void*>(&hook_mkdir), &unused, false},
        {"unlinkat", reinterpret_cast<void*>(&hook_unlinkat), &unused, true},
        {"unlink", reinterpret_cast<void*>(&hook_unlink), &unused, false},
        {"rmdir", reinterpret_cast<void*>(&hook_rmdir), &unused, false},
        {"renameat", reinterpret_cast<void*>(&hook_renameat), &unused, true},
        {"rename", reinterpret_cast<void*>(&hook_rename), &unused, false},
        {"renameat2", reinterpret_cast<void*>(&hook_renameat2), &unused, false},
        {"chmod", reinterpret_cast<void*>(&hook_chmod), &unused, false},
        {"fchmodat", reinterpret_cast<void*>(&hook_fchmodat), &unused, false},
        {"truncate", reinterpret_cast<void*>(&hook_truncate), &unused, false},
        {"statx", reinterpret_cast<void*>(&hook_statx), &unused, true},
        {"stat", reinterpret_cast<void*>(&hook_stat), &unused, false},
        {"lstat", reinterpret_cast<void*>(&hook_lstat), &unused, false},
        {"fstatat", reinterpret_cast<void*>(&hook_fstatat), &unused, false},
        {"readlinkat", reinterpret_cast<void*>(&hook_readlinkat), &unused, false},
        {"readlink", reinterpret_cast<void*>(&hook_readlink), &unused, false},
        {"symlink", reinterpret_cast<void*>(&hook_symlink), &unused, false},
        {"symlinkat", reinterpret_cast<void*>(&hook_symlinkat), &unused, false},
        {"link", reinterpret_cast<void*>(&hook_link), &unused, false},
        {"linkat", reinterpret_cast<void*>(&hook_linkat), &unused, false},
        {"execve", reinterpret_cast<void*>(&hook_execve), &unused, false},
    };

    bool criticalOk = true;
    int failed = 0;
    for (const HookSpec& spec : specs) {
        const HookStatus status = installOne(spec.symbol, spec.replacement, spec.original, spec.critical);
        if (status == HookStatus::Failed) {
            failed++;
            if (spec.critical) criticalOk = false;
        }
    }
    LOGI("syscall hooks: %d installed, %d failed, critical=%s",
         g_installed, failed, criticalOk ? "ok" : "MISSING");
    return criticalOk;
}

int installedCount() { return g_installed; }

}  // namespace cortex::syscall
