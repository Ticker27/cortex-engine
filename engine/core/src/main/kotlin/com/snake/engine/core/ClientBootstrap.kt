package com.snake.engine.core

import android.util.Log
import com.snake.engine.api.EngineContract

/**
 * Client-side half of the attach handshake.
 *
 * The server spawns the slot process by starting a stub component; the stub
 * provider then calls [Engine.onClientAttached] with a [ClientConfig]. Until
 * that happens the process exists but must not run guest code.
 */
object ClientBootstrap {

    private const val TAG = "Snake.ClientBootstrap"

    @Volatile
    var attached: Boolean = false
        private set

    /** Called from `Application.attachBaseContext` in a CLIENT process. */
    fun awaitAttach() {
        Log.i(TAG, "process ${Engine.processName} waiting for attach")
    }

    fun attach(config: ClientConfig) {
        if (!config.isValid()) {
            Log.e(TAG, "attach rejected: contract mismatch ($config)")
            return
        }
        if (attached) {
            Log.w(TAG, "attach ignored: already attached to ${Engine.clientConfig?.packageName}")
            return
        }

        Engine.clientConfig = config
        attached = true

        Native.init(android.os.Build.VERSION.SDK_INT)
        installDefaultIoRules(config)

        Log.i(TAG, "attached: $config")
    }

    /**
     * Guest-visible absolute paths are rewritten into the slot's own data dir.
     * Deny rules are added first so a later, broader redirect cannot re-expose
     * another slot's files.
     */
    private fun installDefaultIoRules(config: ClientConfig) {
        val slotRoot = "${Engine.context.filesDir.parentFile?.absolutePath}/virtual/${
            Math.abs(config.packageName.hashCode())
        }"

        Engine.io.addRule(
            from = "/sdcard/Android/data/${config.packageName}",
            to = "$slotRoot/external",
        )
        Engine.io.addRule(
            from = "/data/data/${config.packageName}",
            to = config.dataDir,
        )
        Engine.io.addRule(
            from = "/data/user/0/${config.packageName}",
            to = config.dataDir,
        )
    }

    internal fun reset() {
        attached = false
    }
}
