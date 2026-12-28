#include <jni.h>

#include "io_policy.h"
#include "log.h"
#include "syscall_hooks.h"

namespace {

// JNI class: com.cortex.engine.core.Native
// Methods registered below match Native.kt exactly.

JavaVM* g_vm = nullptr;

// Helper to call a Java static method on EngineLog.
void jniLog(const char* level, const char* message) {
    JNIEnv* env = nullptr;
    if (g_vm == nullptr || g_vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) {
        return;
    }
    jclass cls = env->FindClass("com/cortex/engine/core/EngineLog");
    if (cls == nullptr) return;
    jmethodID mid = env->GetStaticMethodID(cls, "nativeLog", "(ILjava/lang/String;)V");
    if (mid == nullptr) {
        env->DeleteLocalRef(cls);
        return;
    }
    jstring msg = env->NewStringUTF(message);
    env->CallStaticVoidMethod(cls, mid, static_cast<jint>(level[0]), msg);
    env->DeleteLocalRef(msg);
    env->DeleteLocalRef(cls);
}

}  // namespace

extern "C" {

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void* /*reserved*/) {
    g_vm = vm;
    LOGI("JNI_OnLoad: engine native library initialized");
    return JNI_VERSION_1_6;
}

// ---- io_policy mirror ----------------------------------------------------

JNIEXPORT void JNICALL
Java_com_cortex_engine_core_Native_addIoRule(JNIEnv* env, jclass, jstring from, jstring to,
                                              jint uid, jint flags) {
    if (from == nullptr || to == nullptr) return;
    const char* fromChars = env->GetStringUTFChars(from, nullptr);
    const char* toChars = env->GetStringUTFChars(to, nullptr);
    if (fromChars != nullptr && toChars != nullptr) {
        cortex::io::add(fromChars, toChars, static_cast<int>(uid), static_cast<int>(flags));
    }
    if (fromChars != nullptr) env->ReleaseStringUTFChars(from, fromChars);
    if (toChars != nullptr) env->ReleaseStringUTFChars(to, toChars);
}

JNIEXPORT jboolean JNICALL
Java_com_cortex_engine_core_Native_removeIoRule(JNIEnv* env, jclass, jstring from, jint uid) {
    if (from == nullptr) return JNI_FALSE;
    const char* fromChars = env->GetStringUTFChars(from, nullptr);
    jboolean result = JNI_FALSE;
    if (fromChars != nullptr) {
        result = cortex::io::remove(fromChars, static_cast<int>(uid)) ? JNI_TRUE : JNI_FALSE;
    }
    if (fromChars != nullptr) env->ReleaseStringUTFChars(from, fromChars);
    return result;
}

JNIEXPORT jstring JNICALL
Java_com_cortex_engine_core_Native_translatePath(JNIEnv* env, jclass, jstring path, jint uid) {
    if (path == nullptr) return nullptr;
    const char* pathChars = env->GetStringUTFChars(path, nullptr);
    if (pathChars == nullptr) return nullptr;
    std::string result = cortex::io::translate(pathChars, static_cast<int>(uid));
    env->ReleaseStringUTFChars(path, pathChars);
    return env->NewStringUTF(result.c_str());
}

JNIEXPORT jboolean JNICALL
Java_com_cortex_engine_core_Native_isDenied(JNIEnv* env, jclass, jstring path, jint uid) {
    if (path == nullptr) return JNI_FALSE;
    const char* pathChars = env->GetStringUTFChars(path, nullptr);
    jboolean result = JNI_FALSE;
    if (pathChars != nullptr) {
        result = cortex::io::denied(pathChars, static_cast<int>(uid)) ? JNI_TRUE : JNI_FALSE;
    }
    if (pathChars != nullptr) env->ReleaseStringUTFChars(path, pathChars);
    return result;
}

JNIEXPORT void JNICALL
Java_com_cortex_engine_core_Native_clearIoRules(JNIEnv*, jclass) {
    cortex::io::clear();
}

JNIEXPORT jint JNICALL
Java_com_cortex_engine_core_Native_ioRuleCount(JNIEnv*, jclass) {
    return static_cast<jint>(cortex::io::size());
}

// ---- syscall hooks -------------------------------------------------------

JNIEXPORT jboolean JNICALL
Java_com_cortex_engine_core_Native_installSyscallHooks(JNIEnv*, jclass) {
    return cortex::syscall_hooks::install() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_cortex_engine_core_Native_uninstallSyscallHooks(JNIEnv*, jclass) {
    cortex::syscall_hooks::uninstall();
}

JNIEXPORT jboolean JNICALL
Java_com_cortex_engine_core_Native_isSyscallHooksInstalled(JNIEnv*, jclass) {
    return cortex::syscall_hooks::isInstalled() ? JNI_TRUE : JNI_FALSE;
}

// ---- engine identity / version -------------------------------------------

JNIEXPORT jstring JNICALL
Java_com_cortex_engine_core_Native_engineVersion(JNIEnv* env, jclass) {
    return env->NewStringUTF("vcore-1.0.0");
}

}  // extern "C"
