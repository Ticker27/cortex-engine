// JNI adapter between the Kotlin Engine Service and libvcore (Phase 04).
// Rules from Master Architecture §9.3: JNI_OnLoad only registers natives and
// does no engine work; no JNIEnv* is ever stored across calls; the engine
// handle lives only in this translation unit inside the :engine process.

#include <jni.h>

#include <string>

#include "vortex/vortex_api.h"

namespace {
vortex_engine_t* g_engine = nullptr;

jint toJint(vortex_status_t status) { return static_cast<jint>(status); }

bool readString(JNIEnv* env, jstring value, std::string* out) {
    if (value == nullptr) {
        return false;
    }
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) {
        return false;
    }
    out->assign(chars);
    env->ReleaseStringUTFChars(value, chars);
    return true;
}

const char* engineStateName(vortex_engine_state_t state) {
    switch (state) {
        case VORTEX_ENGINE_UNINITIALIZED: return "UNINITIALIZED";
        case VORTEX_ENGINE_INITIALIZING: return "INITIALIZING";
        case VORTEX_ENGINE_READY: return "READY";
        case VORTEX_ENGINE_STOPPING: return "STOPPING";
        case VORTEX_ENGINE_STOPPED: return "STOPPED";
        case VORTEX_ENGINE_FAILED: return "FAILED";
    }
    return "FAILED";
}

const char* sessionStateName(vortex_session_state_t state) {
    switch (state) {
        case VORTEX_SESSION_CREATED: return "CREATED";
        case VORTEX_SESSION_STARTING: return "STARTING";
        case VORTEX_SESSION_RUNNING: return "RUNNING";
        case VORTEX_SESSION_PAUSING: return "PAUSING";
        case VORTEX_SESSION_PAUSED: return "PAUSED";
        case VORTEX_SESSION_RESUMING: return "RESUMING";
        case VORTEX_SESSION_STOPPING: return "STOPPING";
        case VORTEX_SESSION_STOPPED: return "STOPPED";
        case VORTEX_SESSION_FAILED: return "FAILED";
    }
    return "FAILED";
}

jstring toJavaString(JNIEnv* env, const char* value) {
    return env->NewStringUTF(value);
}

jint nativeInitialize(JNIEnv* /*env*/, jobject /*thiz*/, jint max_sessions,
                      jlong storage_quota_bytes) {
    if (g_engine == nullptr &&
        vortex_engine_create(&g_engine) != VORTEX_OK) {
        return toJint(VORTEX_ERROR_INTERNAL);
    }
    vortex_engine_config_t config{};
    config.struct_size = static_cast<uint32_t>(sizeof(config));
    config.api_version = VORTEX_API_VERSION;
    config.max_sessions = max_sessions > 0
                              ? static_cast<uint32_t>(max_sessions)
                              : 0;
    config.storage_quota_bytes = storage_quota_bytes > 0
                                     ? static_cast<uint64_t>(storage_quota_bytes)
                                     : 0;
    return toJint(vortex_engine_initialize(g_engine, &config));
}

jint nativeShutdown(JNIEnv* /*env*/, jobject /*thiz*/) {
    if (g_engine == nullptr) {
        return toJint(VORTEX_ERROR_NOT_INITIALIZED);
    }
    return toJint(vortex_engine_shutdown(g_engine));
}

jstring nativeGetEngineState(JNIEnv* env, jobject /*thiz*/) {
    if (g_engine == nullptr) {
        return toJavaString(env, "UNINITIALIZED");
    }
    vortex_engine_state_t state = VORTEX_ENGINE_FAILED;
    if (vortex_engine_get_state(g_engine, &state) != VORTEX_OK) {
        return toJavaString(env, "FAILED");
    }
    return toJavaString(env, engineStateName(state));
}

jint sessionOp(JNIEnv* env, jstring session_id, vortex_status_t (*op)(vortex_session_t*)) {
    if (g_engine == nullptr) {
        return toJint(VORTEX_ERROR_NOT_INITIALIZED);
    }
    std::string id;
    if (!readString(env, session_id, &id)) {
        return toJint(VORTEX_ERROR_INVALID_ARGUMENT);
    }
    vortex_session_t* session = nullptr;
    const vortex_status_t found = vortex_session_lookup(g_engine, id.c_str(), &session);
    if (found != VORTEX_OK) {
        return toJint(found);
    }
    return toJint(op(session));
}

jint nativeCreateSession(JNIEnv* env, jobject /*thiz*/, jstring session_id) {
    if (g_engine == nullptr) {
        return toJint(VORTEX_ERROR_NOT_INITIALIZED);
    }
    std::string id;
    if (!readString(env, session_id, &id)) {
        return toJint(VORTEX_ERROR_INVALID_ARGUMENT);
    }
    vortex_session_t* session = nullptr;
    return toJint(vortex_session_create(g_engine, id.c_str(), &session));
}

jint nativeStartSession(JNIEnv* env, jobject thiz, jstring session_id) {
    (void)thiz;
    return sessionOp(env, session_id, vortex_session_start);
}

jint nativePauseSession(JNIEnv* env, jobject thiz, jstring session_id) {
    (void)thiz;
    return sessionOp(env, session_id, vortex_session_pause);
}

jint nativeResumeSession(JNIEnv* env, jobject thiz, jstring session_id) {
    (void)thiz;
    return sessionOp(env, session_id, vortex_session_resume);
}

jint nativeStopSession(JNIEnv* env, jobject thiz, jstring session_id) {
    (void)thiz;
    return sessionOp(env, session_id, vortex_session_stop);
}

jint nativeDestroySession(JNIEnv* env, jobject /*thiz*/, jstring session_id) {
    if (g_engine == nullptr) {
        return toJint(VORTEX_ERROR_NOT_INITIALIZED);
    }
    std::string id;
    if (!readString(env, session_id, &id)) {
        return toJint(VORTEX_ERROR_INVALID_ARGUMENT);
    }
    vortex_session_t* session = nullptr;
    const vortex_status_t found = vortex_session_lookup(g_engine, id.c_str(), &session);
    if (found != VORTEX_OK) {
        return toJint(found);
    }
    vortex_session_destroy(session);
    return toJint(VORTEX_OK);
}

jstring nativeGetSessionState(JNIEnv* env, jobject /*thiz*/, jstring session_id) {
    if (g_engine == nullptr) {
        return toJavaString(env, "NOT_FOUND");
    }
    std::string id;
    if (!readString(env, session_id, &id)) {
        return toJavaString(env, "NOT_FOUND");
    }
    vortex_session_t* session = nullptr;
    if (vortex_session_lookup(g_engine, id.c_str(), &session) != VORTEX_OK) {
        return toJavaString(env, "NOT_FOUND");
    }
    vortex_session_state_t state = VORTEX_SESSION_FAILED;
    if (vortex_session_get_state(session, &state) != VORTEX_OK) {
        return toJavaString(env, "FAILED");
    }
    return toJavaString(env, sessionStateName(state));
}

}  // namespace

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void* /*reserved*/) {
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) {
        return JNI_ERR;
    }
    jclass clazz = env->FindClass("com/vortexion/host/engine/NativeEngine");
    if (clazz == nullptr) {
        return JNI_ERR;
    }
    const JNINativeMethod methods[] = {
        {"nativeInitialize", "(IJ)I", reinterpret_cast<void*>(nativeInitialize)},
        {"nativeShutdown", "()I", reinterpret_cast<void*>(nativeShutdown)},
        {"nativeGetEngineState", "()Ljava/lang/String;",
         reinterpret_cast<void*>(nativeGetEngineState)},
        {"nativeCreateSession", "(Ljava/lang/String;)I",
         reinterpret_cast<void*>(nativeCreateSession)},
        {"nativeStartSession", "(Ljava/lang/String;)I",
         reinterpret_cast<void*>(nativeStartSession)},
        {"nativePauseSession", "(Ljava/lang/String;)I",
         reinterpret_cast<void*>(nativePauseSession)},
        {"nativeResumeSession", "(Ljava/lang/String;)I",
         reinterpret_cast<void*>(nativeResumeSession)},
        {"nativeStopSession", "(Ljava/lang/String;)I",
         reinterpret_cast<void*>(nativeStopSession)},
        {"nativeDestroySession", "(Ljava/lang/String;)I",
         reinterpret_cast<void*>(nativeDestroySession)},
        {"nativeGetSessionState", "(Ljava/lang/String;)Ljava/lang/String;",
         reinterpret_cast<void*>(nativeGetSessionState)},
    };
    if (env->RegisterNatives(clazz, methods,
                             static_cast<jint>(sizeof(methods) / sizeof(methods[0]))) != JNI_OK) {
        return JNI_ERR;
    }
    return JNI_VERSION_1_6;
}
