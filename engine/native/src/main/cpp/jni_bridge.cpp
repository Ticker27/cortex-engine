#include <jni.h>

#include <string>
#include <unistd.h>

#include "io_policy.h"
#include "log.h"
#include "syscall_hooks.h"

namespace {

constexpr const char* kNativeClass = "com/cortex/engine/core/Native";

JavaVM* g_vm = nullptr;
int g_sdk = 0;

// --- lifecycle -------------------------------------------------------------

/**
 * Records the SDK level. The rule table is populated only by the engine
 * (`IoPolicyImpl` → `nativeAddIoRule`); the native layer never seeds paths of
 * its own, so the hooks and the Kotlin policy can never disagree about what a
 * path means.
 */
jboolean jni_init(JNIEnv*, jclass, jint sdk) {
    g_sdk = sdk;
    LOGI("native init: sdk=%d vm=%p", sdk, static_cast<void*>(g_vm));
    return JNI_TRUE;
}

// --- IO policy --------------------------------------------------------------

void jni_add_rule(JNIEnv* env, jclass, jstring from, jstring to, jint uid, jint flags) {
    const char* f = env->GetStringUTFChars(from, nullptr);
    const char* t = env->GetStringUTFChars(to, nullptr);
    if (f != nullptr && t != nullptr) cortex::io::add(f, t, uid, flags);
    if (f != nullptr) env->ReleaseStringUTFChars(from, f);
    if (t != nullptr) env->ReleaseStringUTFChars(to, t);
}

jboolean jni_remove_rule(JNIEnv* env, jclass, jstring from, jint uid) {
    const char* f = env->GetStringUTFChars(from, nullptr);
    if (f == nullptr) return JNI_FALSE;
    const bool removed = cortex::io::remove(f, uid);
    env->ReleaseStringUTFChars(from, f);
    return removed ? JNI_TRUE : JNI_FALSE;
}

jstring jni_translate(JNIEnv* env, jclass, jstring path) {
    const char* p = env->GetStringUTFChars(path, nullptr);
    if (p == nullptr) return nullptr;
    const std::string out = cortex::io::translate(p, static_cast<int>(getuid()));
    env->ReleaseStringUTFChars(path, p);
    return env->NewStringUTF(out.c_str());
}

jboolean jni_denied(JNIEnv* env, jclass, jstring path) {
    const char* p = env->GetStringUTFChars(path, nullptr);
    if (p == nullptr) return JNI_FALSE;
    const bool hit = cortex::io::denied(p, static_cast<int>(getuid()));
    env->ReleaseStringUTFChars(path, p);
    return hit ? JNI_TRUE : JNI_FALSE;
}

jboolean jni_is_managed(JNIEnv* env, jclass, jstring path) {
    const char* p = env->GetStringUTFChars(path, nullptr);
    if (p == nullptr) return JNI_FALSE;
    const bool managed = cortex::io::isManaged(p, static_cast<int>(getuid()));
    env->ReleaseStringUTFChars(path, p);
    return managed ? JNI_TRUE : JNI_FALSE;
}

void jni_clear(JNIEnv*, jclass) { cortex::io::clear(); }

jint jni_rule_count(JNIEnv*, jclass) { return static_cast<jint>(cortex::io::size()); }

// --- hooks ------------------------------------------------------------------

jboolean jni_install_hooks(JNIEnv*, jclass) {
    const bool ok = cortex::syscall::installAll();
    LOGI("installHooks: %s (hooks=%d, sdk=%d)",
         ok ? "critical hooks installed" : "CRITICAL HOOKS MISSING",
         cortex::syscall::installedCount(), g_sdk);
    return ok ? JNI_TRUE : JNI_FALSE;
}

jint jni_hook_count(JNIEnv*, jclass) { return cortex::syscall::installedCount(); }

// JNINativeMethod stores non-const char*; the literals below are never written.
#define CORTEX_JNI(name, sig, fn) \
    { const_cast<char*>(name), const_cast<char*>(sig), reinterpret_cast<void*>(fn) }

const JNINativeMethod kMethods[] = {
        CORTEX_JNI("nativeInit", "(I)Z", &jni_init),
        CORTEX_JNI("nativeAddIoRule", "(Ljava/lang/String;Ljava/lang/String;II)V", &jni_add_rule),
        CORTEX_JNI("nativeRemoveIoRule", "(Ljava/lang/String;I)Z", &jni_remove_rule),
        CORTEX_JNI("nativeTranslate", "(Ljava/lang/String;)Ljava/lang/String;", &jni_translate),
        CORTEX_JNI("nativeIsDenied", "(Ljava/lang/String;)Z", &jni_denied),
        CORTEX_JNI("nativeIsManaged", "(Ljava/lang/String;)Z", &jni_is_managed),
        CORTEX_JNI("nativeClearIoRules", "()V", &jni_clear),
        CORTEX_JNI("nativeIoRuleCount", "()I", &jni_rule_count),
        CORTEX_JNI("nativeInstallHooks", "()Z", &jni_install_hooks),
        CORTEX_JNI("nativeHookCount", "()I", &jni_hook_count),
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
