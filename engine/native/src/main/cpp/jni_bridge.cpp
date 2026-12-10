#include <jni.h>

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

namespace {


constexpr const char* kNativeClass = "com/cortex/engine/core/Native";

JavaVM* g_vm = nullptr;
jobject g_callback = nullptr;
int g_sdk = 0;

// --- libc hooks -------------------------------------------------------------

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
        return static_cast<int>(syscall(__NR_openat, dirfd, translated.c_str(), flags, mode));
    }
    errno = EFAULT;
    return -1;
}

/**
 * libcore's FileOutputStream calls open(2), not openat(2). bionic's open() is a
 * separate wrapper, so hooking openat alone leaves every Java file write
 * untouched — which is exactly what the device log showed.
 */
int hook_open(const char* pathname, int flags, ...) {
    mode_t mode = 0;
    if (pathname == nullptr) { errno = EFAULT; return -1; }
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
    return static_cast<int>(syscall(__NR_openat, AT_FDCWD, translated.c_str(), flags, mode));
}

/**
 * Android app seccomp policy denies faccessat2 (arm64 syscall 439) with a
 * fatal SIGSYS, not with errno=ENOSYS, so a failed call can never fall back:
 * the slot process dies in RenderThread before guest code runs. The only safe
 * path is the three-argument faccessat syscall (48), which every app profile
 * allows because bionic itself relies on it.
 *
 * That syscall cannot carry AT_EACCESS / AT_SYMLINK_NOFOLLOW. Flag-bearing
 * callers get ENOSYS instead of a silent semantic downgrade.
 */
int hook_faccessat(int dirfd, const char* pathname, int mode, int flags) {
    if (pathname == nullptr) { errno = EFAULT; return -1; }
    if (cortex::io::denied(pathname, static_cast<int>(getuid()))) {
        errno = EACCES;
        return -1;
    }

    const std::string translated = translateForCurrentUid(pathname);
    if (flags != 0) {
        errno = ENOSYS;
        return -1;
    }
    return static_cast<int>(syscall(__NR_faccessat, dirfd, translated.c_str(), mode));
}

int hook_mkdirat(int dirfd, const char* pathname, mode_t mode) {
    if (pathname == nullptr) { errno = EFAULT; return -1; }
    if (cortex::io::denied(pathname, static_cast<int>(getuid()))) {
        errno = EACCES;
        return -1;
    }
    const std::string translated = translateForCurrentUid(pathname);
    return static_cast<int>(syscall(__NR_mkdirat, dirfd, translated.c_str(), mode));
}

int hook_statx(int dirfd, const char* pathname, int flags, unsigned int mask, void* buf) {
    if (pathname == nullptr) { errno = EFAULT; return -1; }
    if (cortex::io::denied(pathname, static_cast<int>(getuid()))) {
        errno = EACCES;
        return -1;
    }
    const std::string translated = translateForCurrentUid(pathname);
    return static_cast<int>(syscall(__NR_statx, dirfd, translated.c_str(), flags, mask, buf));
}

void* resolve(const char* symbol) {
    void* handle = dlopen("libc.so", RTLD_NOW);
    if (handle == nullptr) return nullptr;
    void* addr = dlsym(handle, symbol);
    dlclose(handle);
    return addr;
}

bool installResolved(const char* symbol, void* target, void* replacement) {
    if (target == nullptr) {
        LOGW("symbol %s not found", symbol);
        return false;
    }
    if (cortex::hook::isPatched(target, replacement)) {
        LOGI("hook %s already installed", symbol);
        return true;
    }
    if (cortex::hook::isPatched(target)) {
        LOGE("hook %s is patched by an unexpected replacement", symbol);
        return false;
    }
    char error[160] = {0};
    if (!cortex::hook::installInline(target, replacement, nullptr, error, sizeof(error))) {
        LOGE("hook %s failed: %s", symbol, error);
        return false;
    }
    return true;
}

bool installOne(const char* symbol, void* replacement) {
    return installResolved(symbol, resolve(symbol), replacement);
}

// --- JNI --------------------------------------------------------------------

jboolean jni_init(JNIEnv*, jclass, jint sdk) {
    g_sdk = sdk;
    LOGI("native init: sdk=%d", sdk);
    return JNI_TRUE;
}

void jni_add_rule(JNIEnv* env, jclass, jstring from, jstring to, jint uid, jint flags) {
    const char* f = env->GetStringUTFChars(from, nullptr);
    const char* t = env->GetStringUTFChars(to, nullptr);
    cortex::io::add(f, t, uid, flags);
    env->ReleaseStringUTFChars(from, f);
    env->ReleaseStringUTFChars(to, t);
}

jboolean jni_remove_rule(JNIEnv* env, jclass, jstring from, jint uid) {
    const char* f = env->GetStringUTFChars(from, nullptr);
    const bool removed = cortex::io::remove(f, uid);
    env->ReleaseStringUTFChars(from, f);
    return removed ? JNI_TRUE : JNI_FALSE;
}

jstring jni_translate(JNIEnv* env, jclass, jstring path) {
    const char* p = env->GetStringUTFChars(path, nullptr);
    const std::string out = cortex::io::translate(p, static_cast<int>(getuid()));
    env->ReleaseStringUTFChars(path, p);
    return env->NewStringUTF(out.c_str());
}

jboolean jni_denied(JNIEnv* env, jclass, jstring path) {
    const char* p = env->GetStringUTFChars(path, nullptr);
    const bool denied = cortex::io::denied(p, static_cast<int>(getuid()));
    env->ReleaseStringUTFChars(path, p);
    return denied ? JNI_TRUE : JNI_FALSE;
}

void jni_clear(JNIEnv*, jclass) { cortex::io::clear(); }

jint jni_rule_count(JNIEnv*, jclass) { return static_cast<jint>(cortex::io::size()); }

jboolean jni_install_hooks(JNIEnv*, jclass) {
    const auto openatHook = reinterpret_cast<void*>(&hook_openat);
    const auto openHook = reinterpret_cast<void*>(&hook_open);
    const auto faccessatHook = reinterpret_cast<void*>(&hook_faccessat);
    const auto mkdiratHook = reinterpret_cast<void*>(&hook_mkdirat);
    const auto statxHook = reinterpret_cast<void*>(&hook_statx);

    const bool openatOk = installOne("openat", openatHook);
    void* openTarget = resolve("open");
    const bool openOk = installResolved("open", openTarget, openHook);

    // On bionic, open64 may alias open. Do not patch the same entry point twice.
    void* open64Target = resolve("open64");
    const bool open64Ok = open64Target == nullptr || open64Target == openTarget ||
        installResolved("open64", open64Target, openHook);

    const bool faccessatOk = installOne("faccessat", faccessatHook);
    const bool mkdiratOk = installOne("mkdirat", mkdiratHook);
    void* statxTarget = resolve("statx");
    // Bionic exposes the statx wrapper starting at Android R (API 30).
    // On older supported releases the symbol is absent by design, so it is
    // not part of that release's required hook surface.
    const bool statxOk = statxTarget != nullptr
        ? installResolved("statx", statxTarget, statxHook)
        : g_sdk < 30;

    const bool complete = openatOk && openOk && open64Ok &&
                          faccessatOk && mkdiratOk && statxOk;
    LOGI("installHooks: %s (openat=%d open=%d open64=%d faccessat=%d mkdirat=%d statx=%d sdk=%d)",
         complete ? "complete" : "incomplete",
         openatOk, openOk, open64Ok, faccessatOk, mkdiratOk, statxOk, g_sdk);
    return complete ? JNI_TRUE : JNI_FALSE;
}

void jni_set_callback(JNIEnv* env, jclass, jobject callback) {
    if (g_callback != nullptr) {
        env->DeleteGlobalRef(g_callback);
        g_callback = nullptr;
    }
    if (callback != nullptr) {
        g_callback = env->NewGlobalRef(callback);
    }
}

// JNINativeMethod stores non-const char*; the literals below are never written.
#define CORTEX_JNI(name, sig, fn) \
    { const_cast<char*>(name), const_cast<char*>(sig), reinterpret_cast<void*>(fn) }

const JNINativeMethod kMethods[] = {
        CORTEX_JNI("nativeInit", "(I)Z", &jni_init),
        CORTEX_JNI("nativeAddIoRule", "(Ljava/lang/String;Ljava/lang/String;II)V", &jni_add_rule),
        CORTEX_JNI("nativeRemoveIoRule", "(Ljava/lang/String;I)Z", &jni_remove_rule),
        CORTEX_JNI("nativeTranslate", "(Ljava/lang/String;)Ljava/lang/String;", &jni_translate),
        CORTEX_JNI("nativeIsDenied", "(Ljava/lang/String;)Z", &jni_denied),
        CORTEX_JNI("nativeClearIoRules", "()V", &jni_clear),
        CORTEX_JNI("nativeIoRuleCount", "()I", &jni_rule_count),
        CORTEX_JNI("nativeInstallHooks", "()Z", &jni_install_hooks),
        CORTEX_JNI("nativeSetCallback", "(Ljava/lang/Object;)V", &jni_set_callback),
};

}  // namespace

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) {
    g_vm = vm;
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) {
        LOGE("JNI_OnLoad: GetEnv failed");
        return JNI_ERR;
    }

    jclass clazz = env->FindClass(kNativeClass);
    if (clazz == nullptr) {
        LOGE("JNI_OnLoad: class %s not found", kNativeClass);
        return JNI_ERR;
    }
    if (env->RegisterNatives(clazz, kMethods, sizeof(kMethods) / sizeof(kMethods[0])) != JNI_OK) {
        LOGE("JNI_OnLoad: RegisterNatives failed");
        return JNI_ERR;
    }
    env->DeleteLocalRef(clazz);
    return JNI_VERSION_1_6;
}
