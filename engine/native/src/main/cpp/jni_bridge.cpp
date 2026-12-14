#include <jni.h>
#include <vector>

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

int (*orig_openat)(int, const char*, int, mode_t) = nullptr;
int (*orig_faccessat)(int, const char*, int, int) = nullptr;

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
    return orig_openat != nullptr ? orig_openat(dirfd, pathname, flags, mode) : -1;
}

static int (*orig_open)(const char*, int, ...) = nullptr;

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
    return static_cast<int>(syscall(__NR_openat, AT_FDCWD, translated.c_str(), flags, mode));
}

int hook_faccessat(int dirfd, const char* pathname, int mode, int flags) {
    if (pathname == nullptr) return -1;

    if (cortex::io::denied(pathname, static_cast<int>(getuid()))) {
        errno = EACCES;
        return -1;
    }

    const std::string translated = translateForCurrentUid(pathname);
    return static_cast<int>(syscall(__NR_faccessat, dirfd, translated.c_str(), mode, flags));
}

static int (*orig_open64)(const char*, int, ...) = nullptr;
static int (*orig_mkdirat)(int, const char*, mode_t) = nullptr;

int hook_mkdirat(int dirfd, const char* pathname, mode_t mode) {
    if (pathname == nullptr) return -1;
    const std::string translated = translateForCurrentUid(pathname);
    return static_cast<int>(syscall(__NR_mkdirat, dirfd, translated.c_str(), mode));
}

static int (*orig_statx)(int, const char*, int, unsigned int, void*) = nullptr;

int hook_statx(int dirfd, const char* pathname, int flags, unsigned int mask, void* buf) {
    if (pathname == nullptr) return -1;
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
    // Tracked individually: the previous OR-aggregation reported success when
    // only mkdirat installed, leaving File I/O completely unredirected.
    const bool openatOk = installOne("openat", reinterpret_cast<void*>(&hook_openat),
                                     reinterpret_cast<void**>(&orig_openat));
    const bool openOk = installOne("open", reinterpret_cast<void*>(&hook_open),
                                   reinterpret_cast<void**>(&orig_open));
    const bool open64Ok = installOne("open64", reinterpret_cast<void*>(&hook_open),
                                     reinterpret_cast<void**>(&orig_open64));
    const bool faccessatOk = installOne("faccessat", reinterpret_cast<void*>(&hook_faccessat),
                                        reinterpret_cast<void**>(&orig_faccessat));
    const bool mkdiratOk = installOne("mkdirat", reinterpret_cast<void*>(&hook_mkdirat),
                                      reinterpret_cast<void**>(&orig_mkdirat));
    const bool statxOk = installOne("statx", reinterpret_cast<void*>(&hook_statx),
                                    reinterpret_cast<void**>(&orig_statx));

    LOGI("installHooks sdk=%d openat=%d open=%d open64=%d faccessat=%d mkdirat=%d statx=%d",
         g_sdk, openatOk, openOk, open64Ok, faccessatOk, mkdiratOk, statxOk);

    // A hook set without open()/openat() cannot redirect anything.
    return (openOk || openatOk) ? JNI_TRUE : JNI_FALSE;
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


// ---------------------------------------------------------------------------
// JNI reflection bridge.
//
// ART's hidden-API policy filters Java reflection, not JNI. Field/method IDs
// resolved here are therefore reachable on builds where the Kotlin reflection
// returns NoSuchField/NoSuchMethod (observed on API 36).
// ---------------------------------------------------------------------------

static std::vector<jclass> class_chain(JNIEnv* env, jclass cls) {
    std::vector<jclass> chain;
    jclass cur = cls;
    while (cur != nullptr) {
        chain.push_back(cur);
        jclass sup = env->GetSuperclass(cur);
        if (sup == nullptr) break;
        cur = sup;
    }
    return chain;
}

static jfieldID find_field(JNIEnv* env, jobject target, const char* name,
                           jobjectArray signatures) {
    if (target == nullptr || signatures == nullptr) return nullptr;
    jclass cls = env->GetObjectClass(target);
    const jsize count = env->GetArrayLength(signatures);
    auto chain = class_chain(env, cls);
    jfieldID found = nullptr;
    for (jsize i = 0; i < count && found == nullptr; ++i) {
        auto sig = static_cast<jstring>(env->GetObjectArrayElement(signatures, i));
        if (sig == nullptr) continue;
        const char* chars = env->GetStringUTFChars(sig, nullptr);
        for (jclass c : chain) {
            found = env->GetFieldID(c, name, chars);
            if (found != nullptr) break;
            env->ExceptionClear();
        }
        env->ReleaseStringUTFChars(sig, chars);
        env->DeleteLocalRef(sig);
    }
    return found;
}

extern "C" JNIEXPORT jobject JNICALL jni_get_field(JNIEnv* env, jclass, jobject target,
                                                  jstring jname, jobjectArray jsigs) {
    const char* name = env->GetStringUTFChars(jname, nullptr);
    jfieldID id = find_field(env, target, name, jsigs);
    env->ReleaseStringUTFChars(jname, name);
    if (id == nullptr) return nullptr;
    return env->GetObjectField(target, id);
}

extern "C" JNIEXPORT jboolean JNICALL jni_set_field(JNIEnv* env, jclass, jobject target,
                                                    jstring jname, jobjectArray jsigs,
                                                    jobject value) {
    const char* name = env->GetStringUTFChars(jname, nullptr);
    jfieldID id = find_field(env, target, name, jsigs);
    env->ReleaseStringUTFChars(jname, name);
    if (id == nullptr) return JNI_FALSE;
    env->SetObjectField(target, id, value);
    return JNI_TRUE;
}

static std::vector<jvalue> to_jvalues(JNIEnv* env, jobjectArray args) {
    std::vector<jvalue> values;
    if (args == nullptr) return values;
    const jsize n = env->GetArrayLength(args);
    values.resize(static_cast<size_t>(n));
    for (jsize i = 0; i < n; ++i) {
        values[static_cast<size_t>(i)].l = env->GetObjectArrayElement(args, i);
    }
    return values;
}

extern "C" JNIEXPORT jboolean JNICALL jni_call_static_void(JNIEnv* env, jclass, jclass target,
                                                          jstring jname, jstring jsig,
                                                          jobjectArray args) {
    const char* name = env->GetStringUTFChars(jname, nullptr);
    const char* sig = env->GetStringUTFChars(jsig, nullptr);
    jmethodID id = env->GetStaticMethodID(target, name, sig);
    env->ReleaseStringUTFChars(jname, name);
    env->ReleaseStringUTFChars(jsig, sig);
    if (id == nullptr) {
        env->ExceptionClear();
        return JNI_FALSE;
    }
    auto values = to_jvalues(env, args);
    env->CallStaticVoidMethodA(target, id, values.empty() ? nullptr : values.data());
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        return JNI_FALSE;
    }
    return JNI_TRUE;
}

extern "C" JNIEXPORT jobject JNICALL jni_call_object(JNIEnv* env, jclass, jobject target,
                                                     jstring jname, jstring jsig,
                                                     jobjectArray args) {
    const char* name = env->GetStringUTFChars(jname, nullptr);
    const char* sig = env->GetStringUTFChars(jsig, nullptr);
    jmethodID id = env->GetMethodID(env->GetObjectClass(target), name, sig);
    env->ReleaseStringUTFChars(jname, name);
    env->ReleaseStringUTFChars(jsig, sig);
    if (id == nullptr) {
        env->ExceptionClear();
        return nullptr;
    }
    auto values = to_jvalues(env, args);
    jobject result = env->CallObjectMethodA(target, id, values.empty() ? nullptr : values.data());
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        return nullptr;
    }
    return result;
}

extern "C" JNIEXPORT jboolean JNICALL jni_call_void(JNIEnv* env, jclass, jobject target,
                                                   jstring jname, jstring jsig,
                                                   jobjectArray args) {
    const char* name = env->GetStringUTFChars(jname, nullptr);
    const char* sig = env->GetStringUTFChars(jsig, nullptr);
    jmethodID id = env->GetMethodID(env->GetObjectClass(target), name, sig);
    env->ReleaseStringUTFChars(jname, name);
    env->ReleaseStringUTFChars(jsig, sig);
    if (id == nullptr) {
        env->ExceptionClear();
        return JNI_FALSE;
    }
    auto values = to_jvalues(env, args);
    env->CallVoidMethodA(target, id, values.empty() ? nullptr : values.data());
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        return JNI_FALSE;
    }
    return JNI_TRUE;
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
        CORTEX_JNI("nativeGetField",
                   "(Ljava/lang/Object;Ljava/lang/String;[Ljava/lang/String;)Ljava/lang/Object;",
                   &jni_get_field),
        CORTEX_JNI("nativeSetField",
                   "(Ljava/lang/Object;Ljava/lang/String;[Ljava/lang/String;Ljava/lang/Object;)Z",
                   &jni_set_field),
        CORTEX_JNI("nativeCallStaticVoid",
                   "(Ljava/lang/Class;Ljava/lang/String;Ljava/lang/String;[Ljava/lang/Object;)Z",
                   &jni_call_static_void),
        CORTEX_JNI("nativeCallObject",
                   "(Ljava/lang/Object;Ljava/lang/String;Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/Object;",
                   &jni_call_object),
        CORTEX_JNI("nativeCallVoid",
                   "(Ljava/lang/Object;Ljava/lang/String;Ljava/lang/String;[Ljava/lang/Object;)Z",
                   &jni_call_void),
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
