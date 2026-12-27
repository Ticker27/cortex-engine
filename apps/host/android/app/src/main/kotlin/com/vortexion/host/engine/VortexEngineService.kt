package com.vortexion.host.engine

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.RemoteException
import android.os.SystemClock
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong

/**
 * Engine Service running in the :engine process (Master Architecture §5.2).
 *
 * Owns libvcore via [NativeEngine] (JNI, same process only). Every native
 * call is serialized on NativeEngine because Binder delivers calls on a
 * thread pool. Events are emitted to registered callbacks after each state
 * change; the native event callback of the C ABI is wired to AIDL in
 * Phase 05 (PR-05.3), until then this service is the event source.
 */
class VortexEngineService : Service() {

    private val callbacks = CopyOnWriteArrayList<IVortexEventCallback>()
    private val sequence = AtomicLong(1)

    private fun emit(eventType: String, detail: String) {
        val seq = sequence.getAndIncrement()
        val now = SystemClock.elapsedRealtimeNanos()
        for (callback in callbacks) {
            try {
                callback.onEvent(eventType, detail, seq, now)
            } catch (e: RemoteException) {
                callbacks.remove(callback)
            }
        }
    }

    /** Serialized native call; a missing/broken library fails explicitly. */
    private inline fun <T> withNative(errorValue: T, block: () -> T): T =
        try {
            synchronized(NativeEngine) { block() }
        } catch (e: UnsatisfiedLinkError) {
            errorValue
        } catch (e: Exception) {
            errorValue
        }

    private val binder = object : IVortexEngineService.Stub() {
        override fun getProtocolVersion(): Int = VortexProtocol.PROTOCOL_VERSION

        override fun getCapabilities(): Int = VortexProtocol.CAPABILITIES

        override fun getEngineStatus(): String =
            withNative("FAILED") { NativeEngine.nativeGetEngineState() }

        override fun initialize(config: VortexEngineConfig?): Int {
            if (config == null) return VortexErrorCodes.INVALID_ARGUMENT
            val rc = withNative(VortexErrorCodes.INTERNAL) {
                NativeEngine.nativeInitialize(
                    config.maxSessions,
                    config.storageQuotaBytes,
                )
            }
            if (rc == VortexErrorCodes.OK) {
                emit("ENGINE_READY", "error=${VortexErrorCodes.name(rc)}")
            }
            return rc
        }

        override fun shutdown(): Int {
            val rc = withNative(VortexErrorCodes.INTERNAL) {
                NativeEngine.nativeShutdown()
            }
            emit("ENGINE_STOPPED", "error=${VortexErrorCodes.name(rc)}")
            return rc
        }

        private fun sessionOp(opName: String, sessionId: String?, block: () -> Int): Int {
            if (sessionId.isNullOrBlank()) return VortexErrorCodes.INVALID_ARGUMENT
            val rc = withNative(VortexErrorCodes.INTERNAL, block)
            emit("SESSION_$opName", "id=$sessionId error=${VortexErrorCodes.name(rc)}")
            return rc
        }

        override fun createSession(sessionId: String?): Int =
            sessionOp("CREATED", sessionId) { NativeEngine.nativeCreateSession(sessionId!!) }

        override fun startSession(sessionId: String?): Int =
            sessionOp("RUNNING", sessionId) { NativeEngine.nativeStartSession(sessionId!!) }

        override fun pauseSession(sessionId: String?): Int =
            sessionOp("PAUSED", sessionId) { NativeEngine.nativePauseSession(sessionId!!) }

        override fun resumeSession(sessionId: String?): Int =
            sessionOp("RUNNING", sessionId) { NativeEngine.nativeResumeSession(sessionId!!) }

        override fun stopSession(sessionId: String?): Int =
            sessionOp("STOPPED", sessionId) { NativeEngine.nativeStopSession(sessionId!!) }

        override fun destroySession(sessionId: String?): Int =
            sessionOp("DESTROYED", sessionId) { NativeEngine.nativeDestroySession(sessionId!!) }

        override fun getSessionState(sessionId: String?): String {
            if (sessionId.isNullOrBlank()) return "NOT_FOUND"
            return withNative("FAILED") { NativeEngine.nativeGetSessionState(sessionId) }
        }

        override fun registerCallback(callback: IVortexEventCallback?) {
            if (callback == null) return
            val binder = callback.asBinder()
            if (callbacks.none { it.asBinder() == binder }) {
                callbacks.add(callback)
            }
        }

        override fun unregisterCallback(callback: IVortexEventCallback?) {
            if (callback == null) return
            val binder = callback.asBinder()
            callbacks.removeAll { it.asBinder() == binder }
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        runCatching {
            synchronized(NativeEngine) { NativeEngine.nativeShutdown() }
        }
        callbacks.clear()
        super.onDestroy()
    }
}
