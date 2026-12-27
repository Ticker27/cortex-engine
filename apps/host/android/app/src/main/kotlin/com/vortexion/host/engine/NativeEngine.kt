package com.vortexion.host.engine

/**
 * JNI bridge to libvcore (Master Architecture §9.2/§9.3).
 *
 * Accessed only from VortexEngineService, i.e. only inside the :engine
 * process. The host process never loads libvcore. Methods are registered by
 * JNI_OnLoad via RegisterNatives (native/jni/vortex_jni.cpp).
 *
 * The library load MUST NOT throw out of object initialization: if
 * System.loadLibrary fails inside <clinit>, the JVM wraps it in an
 * ExceptionInInitializerError (an Error, not an Exception), which escapes
 * Binder handlers and kills the :engine process on the first native call.
 * [loadError] therefore captures any Throwable and stays observable instead.
 */
object NativeEngine {
    val loadError: String? = try {
        System.loadLibrary("vcore")
        null
    } catch (t: Throwable) {
        "${t.javaClass.simpleName}: ${t.message}"
    }

    val isLoaded: Boolean
        get() = loadError == null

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
