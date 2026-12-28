#include <jni.h>

#include <cstring>
#include <string>
#include <unistd.h>

#include "io_policy.h"
#include "log.h"
#include "syscall_hooks.h"

namespace {

constexpr const char* kNativeClass = "com/cortex/engine/core/Native";

JavaVM* g_vm = nullptr;
jobject g_callback = nullptr;
int g_sdk = 0;

// --- JNI --------------------------------------------------------------------

jboolean jni_init(JNIEnv* env, jclass clazz, jint sdk) {
    g_sdk = sdk;
    LOGI("native init: sdk=%d", sdk);
    // Install a couple of default I/O rules so the virtual filesystem is populated immediately.
    cortex::io::add("/data/data/com.cortex.host/app", "/virtual/app", -1, 0);
    cortex::io::add("/data/data/com.cortex.host/files", "/virtual/files", -1, 0);
    LOGI("default io rules installed");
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
    // Same hook set as the Dart-FFI surface: syscall_hooks.cpp owns the
    // implementations so the two entry points can never drift apart.
    const bool ok = cortex::syscall::installAll();
    LOGI("installHooks: %s (sdk=%d)", ok ? "partial" : "none", g_sdk);
    return ok ? JNI_TRUE : JNI_FALSE;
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
