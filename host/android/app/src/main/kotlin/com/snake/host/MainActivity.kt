package com.snake.host

import android.os.Handler
import android.os.Looper
import com.snake.engine.api.EngineContract
import com.snake.engine.core.Engine
import com.snake.engine.core.activity.ActivityThreadPatcher
import com.snake.engine.core.activity.GuestLauncher
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

/**
 * Single bridge between Dart and the engine.
 *
 * Everything is answered on a background executor: the registry and the slot
 * allocator take locks a guest process may hold, and the UI thread must never
 * wait on a slot.
 */
class MainActivity : FlutterActivity() {

    private val channelName = "snake/engine"
    private val io = java.util.concurrent.Executors.newSingleThreadExecutor()

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)

        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, channelName)
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "status" -> io.execute {
                        runCatching { statusPayload() }
                            .onSuccess { reply(result, it) }
                            .onFailure { replyError(result, it) }
                    }

                    "translate" -> {
                        val path = call.argument<String>("path")
                        if (path == null) {
                            result.error("BAD_ARGS", "path is required", null)
                        } else {
                            io.execute {
                                runCatching { Engine.io.translate(path) }
                                    .onSuccess { reply(result, it) }
                                    .onFailure { replyError(result, it) }
                            }
                        }
                    }

                    "launchProbe" -> {
                        val slot = call.argument<Int>("slot") ?: 0
                        io.execute {
                            runCatching { GuestLauncher.launchProbe(this, slot) }
                                .onSuccess { reply(result, it != null) }
                                .onFailure { replyError(result, it) }
                        }
                    }

                    else -> result.notImplemented()
                }
            }
    }

    private fun statusPayload(): Map<String, Any?> = mapOf(
        "role" to Engine.role.name,
        "process" to Engine.processName,
        "version" to EngineContract.VERSION,
        "services" to Engine.registry.names().sorted(),
        "slots" to Engine.slots.slots().size,
        "busy" to Engine.slots.slots().count { !it.isFree },
        "native" to com.snake.engine.core.Native.available,
        "hook" to ActivityThreadPatcher.isInstalled(),
        "rules" to Engine.io.size(),
    )

    private fun reply(result: MethodChannel.Result, value: Any?) {
        Handler(Looper.getMainLooper()).post { result.success(value) }
    }

    private fun replyError(result: MethodChannel.Result, error: Throwable) {
        Handler(Looper.getMainLooper()).post {
            result.error("ENGINE", error.message ?: error.javaClass.simpleName, null)
        }
    }

    override fun onDestroy() {
        io.shutdown()
        super.onDestroy()
    }
}
