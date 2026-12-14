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

    /** Package the slot is currently serving; null until first attach. */
    @Volatile
    private var attachedPackage: String? = null

    /** Called from `Application.attachBaseContext` in a CLIENT process. */
    fun awaitAttach() {
        EngineLog.i(TAG, "process ${Engine.processName} waiting for attach")
    }

    fun attach(config: ClientConfig) {
        if (!config.isValid()) {
            EngineLog.e(TAG, "attach rejected: contract mismatch ($config)")
            return
        }
        val previous = attachedPackage
        if (attached && previous == config.packageName) {
            EngineLog.w(TAG, "attach ignored: already attached to $previous")
            return
        }
        if (attached) {
            // Slot reuse: the process keeps running but serves another app. Every
            // rule and loader from the previous generation must go, otherwise the
            // new guest sees the old guest's paths (longest-prefix wins).
            EngineLog.w(TAG, "slot reuse: $previous -> ${config.packageName}, clearing rules")
            Engine.io.clear()
        }

        // Must happen before any reflective framework call below.
        HiddenApi.unseal()

        Engine.clientConfig = config
        attached = true
        attachedPackage = config.packageName

        Native.init(android.os.Build.VERSION.SDK_INT)
        installGuestPathRules(config)
        val hooksInstalled = Native.installHooks()
        EngineLog.i(TAG, "io hooks installed=$hooksInstalled rules=${Engine.io.size()}")

        // B2: own the Instrumentation before the first activity is launched.
        val hooked = ActivityThreadPatcher.install()
        EngineLog.i(TAG, "attached: $config (instrumentation=$hooked)")

        if (!hooked) {
            EngineLog.e(TAG, "guest activity launch will not work in this process")
        }
    }

    /**
     * Guest-visible paths → engine paths.
     *
     * A guest sees the layout Android would give it (`/data/app/<pkg>`,
     * `/data/user/0/<pkg>`); the real files live under the host's `root/` tree.
     * These rules are what makes the shell transparent, and they are scoped to
     * the slot's own package so two slots cannot reach each other.
     */
    private fun installGuestPathRules(config: ClientConfig) {
        val appDir = Engine.context.let { com.cortex.engine.core.storage.RootLayout.appDir(it, config.packageName) }
        val userData = java.io.File(config.dataDir)
        val userDe = com.cortex.engine.core.storage.RootLayout.userDe(Engine.context, config.packageName, config.userId)
        val external = com.cortex.engine.core.storage.RootLayout.externalData(Engine.context, config.packageName, config.userId)

        Engine.io.addRule(config.guestDataDir, userData.absolutePath)
        Engine.io.addRule(com.cortex.engine.core.storage.RootLayout.guestDataLegacy(config.packageName), userData.absolutePath)
        Engine.io.addRule(
            com.cortex.engine.core.storage.RootLayout.guestDataDe(config.packageName, config.userId),
            userDe.absolutePath,
        )
        Engine.io.addRule(
            com.cortex.engine.core.storage.RootLayout.guestExternal(config.packageName, config.userId),
            external.absolutePath,
        )
        // The APK's own directory, not the file: a guest may look for the file
        // and for siblings (split apks later).
        Engine.io.addRule(
            com.cortex.engine.core.storage.RootLayout.guestAppDir(config.packageName),
            appDir.absolutePath,
        )

        EngineLog.i(TAG, "rules: ${Engine.io.size()} (guestData=${config.guestDataDir} -> ${userData.absolutePath})")
    }

    internal fun reset() {
        attached = false
        attachedPackage = null
        ActivityThreadPatcher.restore()
    }
}
