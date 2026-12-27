package com.vortexion.host.engine

/**
 * JNI bridge to libvcore (Master Architecture §9.2/§9.3).
 *
 * Accessed only from VortexEngineService, i.e. only inside the :engine
 * process. The host process never loads libvcore. Methods are registered by
 * JNI_OnLoad via RegisterNatives (native/jni/vortex_jni.cpp); this object
 * performs no engine lifecycle work beyond loading the library.
 */
object NativeEngine {
    init {
        System.loadLibrary("vcore")
    }

    external fun nativeInitialize(maxSessions: Int, storageQuotaBytes: Long): Int
    external fun nativeShutdown(): Int
    external fun nativeGetEngineState(): String
    external fun nativeCreateSession(sessionId: String): Int
    external fun nativeStartSession(sessionId: String): Int
    external fun nativePauseSession(sessionId: String): Int
    external fun nativeResumeSession(sessionId: String): Int
    external fun nativeStopSession(sessionId: String): Int
    external fun nativeDestroySession(sessionId: String): Int
    external fun nativeGetSessionState(sessionId: String): String
}
