package com.cortex

import android.os.Handler
import android.os.Looper
import com.cortex.engine.api.EngineContract
import com.cortex.engine.core.Engine
import com.cortex.engine.core.activity.ActivityThreadPatcher
import com.cortex.engine.core.activity.GuestLauncher
import com.cortex.engine.core.apps.AppInstaller
import com.cortex.engine.core.apps.PackageRepository
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import java.io.File

/**
 * Single bridge between Dart and the engine.
 *
 * Every handler runs on the engine executor: an install copies megabytes and the
 * slot allocator takes locks a guest process may hold. Results are posted back to
 * the UI thread explicitly so a long install never blocks the first frame.
 */
class MainActivity : FlutterActivity() {

    private val channelName = "cortex/engine"
    private val io = java.util.concurrent.Executors.newSingleThreadExecutor()

    /**
     * Slot tokens minted by acquire, kept so `stop` can present the bearer
     * token the control plane requires. Cleared when the slot is stopped.
     */
    private val slotTokens = java.util.concurrent.ConcurrentHashMap<Int, Long>()

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)

        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, channelName)
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "status" -> background(result) { statusPayload() }
                    "logs" -> background(result) { com.cortex.engine.core.EngineLog.snapshot(120) }
                    "apps" -> background(result) { appsPayload() }

                    "translate" -> {
                        val path = call.argument<String>("path")
                        if (path == null) {
                            result.error("BAD_ARGS", "path is required", null)
                        } else {
                            background(result) { Engine.io.translate(path) }
                        }
                    }

                    "import" -> {
                        val pkg = call.argument<String>("package")
                        if (pkg == null) {
                            result.error("BAD_ARGS", "package is required", null)
                        } else {
                            background(result) {
                                val res = AppInstaller.installInstalledPackage(this, pkg)
                                resultPayload(res.ok, res.app?.packageName, res.error)
                            }
                        }
                    }

                    "install" -> {
                        val path = call.argument<String>("path")
                        if (path == null) {
                            result.error("BAD_ARGS", "path is required", null)
                        } else {
                            background(result) {
                                val res = AppInstaller.install(this, File(path))
                                resultPayload(res.ok, res.app?.packageName, res.error)
                            }
                        }
                    }

                    "launch" -> {
                        val packageName = call.argument<String>("package")
                        val slot = call.argument<Int>("slot") ?: 0
                        val app = packageName?.let { PackageRepository.find(it) }
                        if (app == null) {
                            result.error("NOT_INSTALLED", "no app $packageName", null)
                        } else {
                            background(result) {
                                val res = GuestLauncher.launch(this, slot, app)
                                res.token?.let { slotTokens[slot] = it }
                                resultPayload(res.started, app.packageName, res.reason)
                            }
                        }
                    }

                    "launchProbe" -> {
                        val slot = call.argument<Int>("slot") ?: 0
                        background(result) {
                            val res = GuestLauncher.launchProbe(this, slot)
                            res.token?.let { slotTokens[slot] = it }
                            resultPayload(res.started, "probe", res.reason)
                        }
                    }

                    "stop" -> {
                        val slot = call.argument<Int>("slot")
                        if (slot == null) {
                            result.error("BAD_ARGS", "slot is required", null)
                        } else {
                            background(result) {
                                val token = slotTokens.remove(slot) ?: 0L
                                val code = com.cortex.engine.core.client.SlotManagerClient.stop(this, slot, token)
                                resultPayload(code == com.cortex.engine.api.EngineContract.RESULT_OK, null, "code=$code")
                            }
                        }
                    }

                    "slots" -> background(result) {
                        com.cortex.engine.core.client.SlotManagerClient.list(this).map { state ->
                            mapOf(
                                "id" to state.id,
                                "package" to state.packageName,
                                "generation" to state.generation,
                                "free" to state.isFree,
                            )
                        }
                    }

                    else -> result.notImplemented()
                }
            }
    }

    private fun background(result: MethodChannel.Result, block: () -> Any?) {
        io.execute {
            runCatching(block)
                .onSuccess { reply(result, it) }
                .onFailure { replyError(result, it) }
        }
    }

    private fun statusPayload(): Map<String, Any?> = mapOf(
        "role" to Engine.role.name,
        "process" to Engine.processName,
        "version" to EngineContract.VERSION,
        "services" to Engine.registry.names().sorted(),
        "slots" to Engine.slots.slots().size,
        "busy" to Engine.slots.slots().count { !it.isFree },
        "native" to com.cortex.engine.core.Native.available,
        "hook" to ActivityThreadPatcher.isInstalled(),
        "rules" to Engine.io.size(),
        "installed" to PackageRepository.all().size,
    )

    private fun appsPayload(): List<Map<String, Any?>> = PackageRepository.all().map { app ->
        mapOf(
            "package" to app.packageName,
            "label" to app.label,
            "version" to app.versionName,
            "activities" to app.activities.size,
            "launch" to app.launchActivity,
        )
    }

    private fun resultPayload(ok: Boolean, packageName: String?, error: String?) = mapOf(
        "ok" to ok,
        "package" to packageName,
        "error" to error,
    )

    private fun reply(result: MethodChannel.Result, value: Any?) {
        Handler(Looper.getMainLooper()).post { result.success(value) }
    }

    private fun replyError(result: MethodChannel.Result, error: Throwable) {
        Handler(Looper.getMainLooper()).post {
            result.error("ENGINE", error.message ?: error.javaClass.simpleName, null)
        }
    }

    override fun onResume() {
        super.onResume()
        // Foreground is the only moment a foreground service may be started.
        runCatching { com.cortex.engine.stub.DaemonService.start(this) }
    }

    override fun onDestroy() {
        io.shutdown()
        super.onDestroy()
    }
}
