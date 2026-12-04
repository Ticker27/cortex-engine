package com.cortex.engine.core

import com.cortex.engine.core.EngineLog
import com.cortex.engine.api.EngineContract
import com.cortex.engine.core.activity.ActivityThreadPatcher

/**
 * Client-side half of the attach handshake.
 *
 * The server spawns the slot process by starting a stub component; the stub
 * provider then calls [Engine.onClientAttached] with a [ClientConfig]. Only
 * after that may the process run guest code — and only after that is the
 * ActivityThread instrumentation swapped in.
 */
object ClientBootstrap {

    private const val TAG = "Cortex.ClientBootstrap"

    @Volatile
    var attached: Boolean = false
        private set

    /** Called from `Application.attachBaseContext` in a CLIENT process. */
    fun awaitAttach() {
        EngineLog.i(TAG, "process ${Engine.processName} waiting for attach")
    }

    fun attach(config: ClientConfig) {
        if (!config.isValid()) {
            EngineLog.e(TAG, "attach rejected: contract mismatch ($config)")
            return
        }
        if (attached) {
            EngineLog.w(TAG, "attach ignored: already attached to ${Engine.clientConfig?.packageName}")
            return
        }

        Engine.clientConfig = config
        attached = true

        Native.init(android.os.Build.VERSION.SDK_INT)
        installDefaultIoRules(config)

        // B2: own the Instrumentation before the first activity is launched.
        val hooked = ActivityThreadPatcher.install()
        EngineLog.i(TAG, "attached: $config (instrumentation=$hooked)")

        if (!hooked) {
            EngineLog.e(TAG, "guest activity launch will not work in this process")
        }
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
        ActivityThreadPatcher.restore()
    }
}
