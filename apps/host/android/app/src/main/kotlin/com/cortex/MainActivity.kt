package com.cortex

import android.os.Handler
import android.os.Looper
import com.cortex.engine.EngineClient
import com.cortex.engine.IVortexEngineService
import com.cortex.engine.VortexEngineConfig
import com.cortex.engine.VortexErrorCodes
import com.cortex.engine.SessionFileStore
import com.cortex.engine.VortexProtocol
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodChannel
import java.util.concurrent.Executors

/**
 * Flutter host entry point (Master Architecture §5.1, Phase 02/03).
 *
 * Dart talks to this activity through a typed method channel; this class in
 * turn talks to the :engine process through AIDL (EngineClient). Dart FFI is
 * never used to reach the engine. All Binder calls run on a single background
 * executor; results and events are posted back to the main thread.
 */
class MainActivity : FlutterActivity() {

    private val io = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var eventSink: EventChannel.EventSink? = null

    private val engineClient: EngineClient by lazy {
        EngineClient(
            context = applicationContext,
            onEvent = { eventType, detail, sequence ->
                postEvent(mapOf("type" to eventType, "detail" to detail, "sequence" to sequence))
            },
            onDisconnected = {
                postEvent(
                    mapOf(
                        "type" to "ENGINE_DISCONNECTED",
                        "detail" to "binder died or service disconnected",
                        "sequence" to -1L,
                    ),
                )
            },
        )
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)

        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, CHANNEL)
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "getStatus" -> background(result) { statusPayload() }
                    "initialize" -> background(result) {
                        withService { svc ->
                            val rc = svc.initialize(
                                VortexEngineConfig(
                                    apiVersion = VortexProtocol.API_VERSION,
                                    maxSessions = 16,
                                    storageQuotaBytes = SessionFileStore.DEFAULT_QUOTA_BYTES,
                                ),
                            )
                            resultPayload(rc, svc, null)
                        }
                    }
                    "shutdown" -> background(result) {
                        withService { svc -> resultPayload(svc.shutdown(), svc, null) }
                    }
                    "createSession" -> sessionCall(result, call.argument<String>("sessionId")) { svc, id ->
                        resultPayload(svc.createSession(id), svc, id)
                    }
                    "startSession" -> sessionCall(result, call.argument<String>("sessionId")) { svc, id ->
                        resultPayload(svc.startSession(id), svc, id)
                    }
                    "pauseSession" -> sessionCall(result, call.argument<String>("sessionId")) { svc, id ->
                        resultPayload(svc.pauseSession(id), svc, id)
                    }
                    "resumeSession" -> sessionCall(result, call.argument<String>("sessionId")) { svc, id ->
                        resultPayload(svc.resumeSession(id), svc, id)
                    }
                    "stopSession" -> sessionCall(result, call.argument<String>("sessionId")) { svc, id ->
                        resultPayload(svc.stopSession(id), svc, id)
                    }
                    "destroySession" -> sessionCall(result, call.argument<String>("sessionId")) { svc, id ->
                        resultPayload(svc.destroySession(id), svc, id)
                    }
                    "getSessionState" -> sessionCall(result, call.argument<String>("sessionId")) { svc, id ->
                        mapOf(
                            "errorCode" to VortexErrorCodes.OK,
                            "errorName" to VortexErrorCodes.name(VortexErrorCodes.OK),
                            "engineState" to svc.engineStatus,
                            "sessionState" to svc.getSessionState(id),
                        )
                    }
                    "writeSessionFile" -> {
                        val filePath = call.argument<String>("path") ?: ""
                        val content = call.argument<String>("content") ?: ""
                        sessionCall(result, call.argument<String>("sessionId")) { svc, id ->
                            resultPayload(svc.writeSessionFile(id, filePath, content), svc, id)
                        }
                    }
                    "deleteSessionFile" -> {
                        val filePath = call.argument<String>("path") ?: ""
                        sessionCall(result, call.argument<String>("sessionId")) { svc, id ->
                            resultPayload(svc.deleteSessionFile(id, filePath), svc, id)
                        }
                    }
                    "readSessionFile" -> {
                        val filePath = call.argument<String>("path") ?: ""
                        sessionCall(result, call.argument<String>("sessionId")) { svc, id ->
                            mapOf(
                                "errorCode" to VortexErrorCodes.OK,
                                "errorName" to VortexErrorCodes.name(VortexErrorCodes.OK),
                                "engineState" to svc.engineStatus,
                                "sessionState" to svc.getSessionState(id),
                                "content" to svc.readSessionFile(id, filePath),
                            )
                        }
                    }
                    "listSessionFiles" -> sessionCall(
                        result,
                        call.argument<String>("sessionId"),
                    ) { svc, id ->
                        mapOf(
                            "errorCode" to VortexErrorCodes.OK,
                            "errorName" to VortexErrorCodes.name(VortexErrorCodes.OK),
                            "engineState" to svc.engineStatus,
                            "sessionState" to svc.getSessionState(id),
                            "files" to svc.listSessionFiles(id),
                        )
                    }
                    else -> result.notImplemented()
                }
            }

        EventChannel(flutterEngine.dartExecutor.binaryMessenger, EVENTS_CHANNEL)
            .setStreamHandler(object : EventChannel.StreamHandler {
                override fun onListen(arguments: Any?, sink: EventChannel.EventSink?) {
                    eventSink = sink
                }

                override fun onCancel(arguments: Any?) {
                    eventSink = null
                }
            })
    }

    private fun withService(block: (IVortexEngineService) -> Map<String, Any?>): Map<String, Any?> {
        val svc = engineClient.ensureBound()
            ?: return unavailablePayload("engine service unavailable (bind timeout)")
        return block(svc)
    }

    private fun unavailablePayload(error: String): Map<String, Any?> = mapOf(
        "errorCode" to VortexErrorCodes.INTERNAL,
        "errorName" to VortexErrorCodes.name(VortexErrorCodes.INTERNAL),
        "engineState" to "UNAVAILABLE",
        "sessionState" to null,
        "error" to error,
    )

    private fun resultPayload(
        errorCode: Int,
        svc: IVortexEngineService,
        sessionId: String?,
    ): Map<String, Any?> = mapOf(
        "errorCode" to errorCode,
        "errorName" to VortexErrorCodes.name(errorCode),
        "engineState" to runCatching { svc.engineStatus }.getOrDefault("UNAVAILABLE"),
        "sessionState" to sessionId?.let {
            runCatching { svc.getSessionState(it) }.getOrDefault(null)
        },
        "nativeLoadError" to runCatching { svc.nativeLoadError }.getOrNull(),
    )

    private fun statusPayload(): Map<String, Any?> {
        val svc = engineClient.ensureBound()
            ?: return mapOf(
                "connected" to false,
                "protocolVersion" to VortexProtocol.PROTOCOL_VERSION,
                "capabilities" to 0,
                "engineState" to "UNAVAILABLE",
                "bindError" to engineClient.diagnostics(),
            )
        return mapOf(
            "connected" to true,
            "protocolVersion" to runCatching { svc.protocolVersion }
                .getOrDefault(VortexProtocol.PROTOCOL_VERSION),
            "capabilities" to runCatching { svc.capabilities }.getOrDefault(0),
            "engineState" to runCatching { svc.engineStatus }.getOrDefault("UNAVAILABLE"),
            "nativeLoadError" to runCatching { svc.nativeLoadError }.getOrNull(),
            "eventDiagnostics" to runCatching { svc.eventDiagnostics }.getOrNull(),
        )
    }

    private fun sessionCall(
        result: MethodChannel.Result,
        sessionId: String?,
        handler: (IVortexEngineService, String) -> Map<String, Any?>,
    ) {
        if (sessionId.isNullOrBlank()) {
            result.error("BAD_ARGS", "sessionId is required", null)
            return
        }
        background(result) { withService { svc -> handler(svc, sessionId) } }
    }

    private fun background(result: MethodChannel.Result, block: () -> Map<String, Any?>) {
        io.execute {
            val value = runCatching(block)
            mainHandler.post {
                value
                    .onSuccess { result.success(it) }
                    .onFailure { result.error("ENGINE", it.message ?: it.javaClass.simpleName, null) }
            }
        }
    }

    private fun postEvent(event: Map<String, Any?>) {
        mainHandler.post { eventSink?.success(event) }
    }

    override fun onDestroy() {
        engineClient.unbind()
        io.shutdown()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL = "com.cortex/engine"
        const val EVENTS_CHANNEL = "com.cortex/events"
    }
}
