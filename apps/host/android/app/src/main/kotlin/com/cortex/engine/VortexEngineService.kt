package com.cortex.engine

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.Process
import android.os.RemoteException
import android.os.SystemClock
import android.util.Log
import java.io.File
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

    // First usable Phase 06 slice: text files in a per-session workspace
    // under app-private storage, owned by this :engine process.
    private val fileStore: SessionFileStore by lazy {
        SessionFileStore(File(filesDir, "vfs"))
    }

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
                if (config.storageQuotaBytes > 0) {
                    runCatching { fileStore.setQuotaBytes(config.storageQuotaBytes) }
                }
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

        private fun liveSessionStatus(sessionId: String?): Int {
            if (sessionId.isNullOrBlank()) return VortexErrorCodes.INVALID_ARGUMENT
            if (NativeEngine.loadError != null) return VortexErrorCodes.INTERNAL
            val engineState = withNative("FAILED") { NativeEngine.nativeGetEngineState() }
            if (engineState == "UNINITIALIZED" || engineState == "STOPPED") {
                return VortexErrorCodes.NOT_INITIALIZED
            }
            if (engineState == "FAILED") return VortexErrorCodes.INTERNAL
            val sessionState = withNative("FAILED") {
                NativeEngine.nativeGetSessionState(sessionId)
            }
            return when (sessionState) {
                "FAILED" -> VortexErrorCodes.INTERNAL
                "NOT_FOUND" -> VortexErrorCodes.NOT_FOUND
                else -> VortexErrorCodes.OK
            }
        }

        private fun fileErrorEnvelope(code: Int): String =
            "ERROR\t${VortexErrorCodes.name(code)}"

        private fun emitFileEvent(
            eventType: String,
            sessionId: String,
            path: String,
            rc: Int,
            sizeBytes: Long = -1,
        ) {
            val safePath = path.replace(Regex("[\\r\\n\\t]"), "_")
            val sizePart = if (sizeBytes >= 0) " size=$sizeBytes" else ""
            emit(eventType, "id=$sessionId path=$safePath error=${VortexErrorCodes.name(rc)}$sizePart")
        }

        override fun writeSessionFile(
            sessionId: String?,
            path: String?,
            content: String?,
        ): Int {
            if (sessionId.isNullOrBlank() || path.isNullOrBlank()) {
                return VortexErrorCodes.INVALID_ARGUMENT
            }
            val sid = sessionId!!
            val filePath = path!!
            val live = liveSessionStatus(sid)
            if (live != VortexErrorCodes.OK) {
                emitFileEvent("FILE_SAVE_FAILED", sid, filePath, live)
                return live
            }
            return try {
                val saved = fileStore.write(sid, filePath, content ?: "")
                emitFileEvent("FILE_SAVED", sid, filePath, VortexErrorCodes.OK, saved.sizeBytes)
                VortexErrorCodes.OK
            } catch (e: SessionFileStore.Failure) {
                emitFileEvent("FILE_SAVE_FAILED", sid, filePath, e.status)
                e.status
            } catch (t: Throwable) {
                Log.w(TAG, "session file write failed", t)
                emitFileEvent("FILE_SAVE_FAILED", sid, filePath, VortexErrorCodes.INTERNAL)
                VortexErrorCodes.INTERNAL
            }
        }

        override fun readSessionFile(sessionId: String?, path: String?): String {
            if (sessionId.isNullOrBlank() || path.isNullOrBlank()) {
                return fileErrorEnvelope(VortexErrorCodes.INVALID_ARGUMENT)
            }
            val sid = sessionId!!
            val filePath = path!!
            val live = liveSessionStatus(sid)
            if (live != VortexErrorCodes.OK) {
                emitFileEvent("FILE_LOAD_FAILED", sid, filePath, live)
                return fileErrorEnvelope(live)
            }
            return try {
                val content = fileStore.read(sid, filePath)
                emitFileEvent(
                    "FILE_LOADED", sid, filePath, VortexErrorCodes.OK,
                    content.toByteArray(Charsets.UTF_8).size.toLong(),
                )
                "OK\n$content"
            } catch (e: SessionFileStore.Failure) {
                emitFileEvent("FILE_LOAD_FAILED", sid, filePath, e.status)
                fileErrorEnvelope(e.status)
            } catch (t: Throwable) {
                Log.w(TAG, "session file read failed", t)
                emitFileEvent("FILE_LOAD_FAILED", sid, filePath, VortexErrorCodes.INTERNAL)
                fileErrorEnvelope(VortexErrorCodes.INTERNAL)
            }
        }

        override fun listSessionFiles(sessionId: String?): String {
            if (sessionId.isNullOrBlank()) {
                return fileErrorEnvelope(VortexErrorCodes.INVALID_ARGUMENT)
            }
            val sid = sessionId!!
            val live = liveSessionStatus(sid)
            if (live != VortexErrorCodes.OK) {
                emitFileEvent("FILES_LIST_FAILED", sid, "", live)
                return fileErrorEnvelope(live)
            }
            return try {
                val entries = fileStore.list(sid)
                emit("FILES_LISTED", "id=$sid count=${entries.size} error=OK")
                entries.joinToString("\n") { "${it.path}\t${it.sizeBytes}" }
            } catch (t: Throwable) {
                Log.w(TAG, "session file list failed", t)
                emitFileEvent("FILES_LIST_FAILED", sid, "", VortexErrorCodes.INTERNAL)
                fileErrorEnvelope(VortexErrorCodes.INTERNAL)
            }
        }

        override fun deleteSessionFile(sessionId: String?, path: String?): Int {
            if (sessionId.isNullOrBlank() || path.isNullOrBlank()) {
                return VortexErrorCodes.INVALID_ARGUMENT
            }
            val sid = sessionId!!
            val filePath = path!!
            val live = liveSessionStatus(sid)
            if (live != VortexErrorCodes.OK) {
                emitFileEvent("FILE_DELETE_FAILED", sid, filePath, live)
                return live
            }
            return try {
                val deleted = fileStore.delete(sid, filePath)
                emitFileEvent(
                    "FILE_DELETED", sid, filePath, VortexErrorCodes.OK, deleted.sizeBytes,
                )
                VortexErrorCodes.OK
            } catch (e: SessionFileStore.Failure) {
                emitFileEvent("FILE_DELETE_FAILED", sid, filePath, e.status)
                e.status
            } catch (t: Throwable) {
                Log.w(TAG, "session file delete failed", t)
                emitFileEvent("FILE_DELETE_FAILED", sid, filePath, VortexErrorCodes.INTERNAL)
                VortexErrorCodes.INTERNAL
            }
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
