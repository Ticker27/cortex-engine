package com.cortex.engine

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.Process
import android.os.RemoteException
import android.os.SystemClock
import android.util.Log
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
 *
 * Native failures never escape a Binder handler: [withNative] catches
 * Throwable (including LinkageError from a failed library load, which killed
 * this process on first use before 2026-12-27) and returns the contract
 * error code instead. The load failure itself is reported via
 * [IVortexEngineService.getNativeLoadError] and logcat tag `Cortex Engine`.
 */
class VortexEngineService : Service() {

    private val callbacks = CopyOnWriteArrayList<IVortexEventCallback>()
    private val sequence = AtomicLong(1)

    // Phase 05 bounded event queue (§10): Binder threads only enqueue
    // (non-blocking); a single dispatcher thread delivers in FIFO order, so a
    // slow/dead callback can never stall lifecycle calls or reorder events.
    // Overflow policy lives in BoundedEventQueue (drop-oldest, counted).
    private data class QueuedEvent(
        val eventType: String,
        val detail: String,
        val seq: Long,
        val timestampNanos: Long,
    )

    private val eventQueue = BoundedEventQueue<QueuedEvent>(EVENT_QUEUE_CAPACITY)

    private val dispatcherLock = Object()

    private var dispatcherThread = newDispatcherThread()

    private fun newDispatcherThread(): Thread =
        Thread(::dispatchLoop, "vortex-event-dispatcher")

    /**
     * Starts the dispatcher if needed. Self-healing by design: a lost start
     * (or a dead thread) must never silently black-hole events again —
     * emit() calls this on every event, and onCreate calls it up front.
     */
    private fun ensureDispatcherRunning() {
        synchronized(dispatcherLock) {
            if (!dispatcherThread.isAlive) {
                dispatcherThread = newDispatcherThread()
                dispatcherThread.start()
                Log.i(TAG, "event dispatcher (re)started")
            }
        }
    }

    private fun emit(eventType: String, detail: String) {
        ensureDispatcherRunning()
        val event = QueuedEvent(
            eventType = eventType,
            detail = detail,
            seq = sequence.getAndIncrement(),
            timestampNanos = SystemClock.elapsedRealtimeNanos(),
        )
        if (!eventQueue.offer(event)) {
            Log.w(
                TAG,
                "event queue full, dropped incoming $eventType " +
                    "(dropped=${eventQueue.droppedCount})",
            )
        }
    }

    private fun dispatchLoop() {
        while (!Thread.currentThread().isInterrupted) {
            val event = eventQueue.poll(100) ?: continue
            Log.i(
                TAG,
                "event delivered seq=${event.seq} type=${event.eventType} " +
                    "callbacks=${callbacks.size}",
            )
            for (callback in callbacks) {
                try {
                    callback.onEvent(
                        event.eventType,
                        event.detail,
                        event.seq,
                        event.timestampNanos,
                    )
                } catch (e: RemoteException) {
                    callbacks.remove(callback)
                } catch (t: Throwable) {
                    // A misbehaving callback must not kill the dispatcher:
                    // other callbacks still receive subsequent events.
                    Log.w(TAG, "event callback failed type=${event.eventType}", t)
                }
            }
        }
    }

    /** Serialized native call; ANY failure (incl. linkage) fails explicitly. */
    private inline fun <T> withNative(errorValue: T, block: () -> T): T =
        try {
            synchronized(NativeEngine) { block() }
        } catch (t: Throwable) {
            Log.w(TAG, "native call failed", t)
            errorValue
        }

    private val binder = object : IVortexEngineService.Stub() {
        override fun getProtocolVersion(): Int = VortexProtocol.PROTOCOL_VERSION

        override fun getCapabilities(): Int = VortexProtocol.CAPABILITIES

        override fun getEngineStatus(): String {
            if (NativeEngine.loadError != null) return "FAILED"
            return withNative("FAILED") { NativeEngine.nativeGetEngineState() }
        }

        override fun getNativeLoadError(): String? = NativeEngine.loadError

        override fun getEventDiagnostics(): String =
            "queueSize=${eventQueue.size} dropped=${eventQueue.droppedCount} " +
                "callbacks=${callbacks.size} dispatcherAlive=${dispatcherThread.isAlive} " +
                "nextSeq=$sequence"

        override fun initialize(config: VortexEngineConfig?): Int {
            if (config == null) return VortexErrorCodes.INVALID_ARGUMENT
            val rc = withNative(VortexErrorCodes.INTERNAL) {
                NativeEngine.nativeInitialize(
                    config.maxSessions,
                    config.storageQuotaBytes,
                )
            }
            Log.i(
                TAG,
                "initialize rc=${VortexErrorCodes.name(rc)} loadError=${NativeEngine.loadError}",
            )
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
            Log.i(TAG, "callback registered, total=${callbacks.size}")
        }

        override fun unregisterCallback(callback: IVortexEventCallback?) {
            if (callback == null) return
            val binder = callback.asBinder()
            callbacks.removeAll { it.asBinder() == binder }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ensureDispatcherRunning()
        // Touching NativeEngine here forces the library load attempt in the
        // :engine process at service creation (not mid-Binder-call), and the
        // outcome is captured in NativeEngine.loadError for diagnostics.
        Log.i(
            TAG,
            "engine service created pid=${Process.myPid()} " +
                "nativeLoadError=${NativeEngine.loadError}",
        )
    }

    override fun onBind(intent: Intent?): IBinder {
        Log.i(TAG, "engine service bind pid=${Process.myPid()}")
        return binder
    }

    override fun onDestroy() {
        runCatching {
            synchronized(NativeEngine) { NativeEngine.nativeShutdown() }
        }
        dispatcherThread.interrupt()
        runCatching { dispatcherThread.join(1_000) }
        callbacks.clear()
        Log.i(TAG, "event queue drained dropped=${eventQueue.droppedCount}")
        Log.i(TAG, "engine service destroyed pid=${Process.myPid()}")
        super.onDestroy()
    }

    companion object {
        private const val TAG = "Cortex Engine"

        /** Bounded delivery queue capacity (§10); overflow drops oldest. */
        private const val EVENT_QUEUE_CAPACITY = 256
    }
}
