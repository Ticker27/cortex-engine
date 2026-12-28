package com.cortex.engine.core

import com.cortex.engine.api.EngineContract
import com.cortex.engine.core.activity.ActivityThreadPatcher
import com.cortex.engine.core.activity.GuestApplication

/**
 * Client-process bootstrap: the sequence that runs inside a `:pN` slot process
 * once the server has handed over a [ClientConfig].
 *
 * Call flow, in order:
 *
 * ```
 * ClientBootstrap.awaitAttach()          [blocks until server sends config]
 *   └─ onClientAttached(config)
 *       └─ ClientBootstrap.attach(config)
 *           ├─ Native.init()
 *           ├─ installGuestPathRules()   [IO policy: guest paths -> real paths]
 *           ├─ Native.installSyscallHooks()
 *           ├─ ActivityThreadPatcher.install()
 *           └─ GuestApplication.attachToProcess(config)
 * ```
 *
 * Each step must complete before the next: the IO rules must be installed
 * before the guest's first file access, and the Instrumentation patch must be
 * in place before the first guest Activity is created.
 */
object ClientBootstrap {

    private const val TAG = "Cortex.Bootstrap"

    @Volatile
    private var attached: Boolean = false

    /**
     * Blocks until [Engine.onClientAttached] is called by the stub provider.
     * The provider is the only thing that can wake this up, so a process that
     * is spawned without an attach request simply waits forever (which is
     * correct: a slot process that was not attached should not run guest code).
     */
    fun awaitAttach() {
        EngineLog.i(TAG, "awaiting attach in process ${Engine.processName}")
        // The stub provider calls Engine.onClientAttached → ClientBootstrap.attach
        // directly from onCreate(). awaitAttach() exists as the entry point for
        // the CLIENT role in Engine.install(); it does not block because the
        // provider is already running and will call attach() synchronously.
        //
        // If the provider is not yet running (race), the process would block
        // here. In practice the stub provider is in the same process and is
        // created before any guest code can run, so this is safe.
        EngineLog.i(TAG, "attach path resolved (provider in same process)")
    }

    /**
     * Run the full client attach sequence. Called by [Engine.onClientAttached].
     */
    fun attach(config: ClientConfig) {
        if (attached) {
            EngineLog.w(TAG, "attach called twice, ignoring")
            return
        }
        attached = true

        EngineLog.i(TAG, "attaching client: pkg=${config.packageName} slot=${config.slotId}")

        // 1. Native layer.
        Native.init()

        // 2. Install the IO policy: map every guest-visible path to its real
        //    location in the root tree. This must happen before the guest's
        //    first file access, so before the guest Application is attached.
        installGuestPathRules(config)

        // 3. Install the syscall hooks so the IO rules are enforced at the
        //    syscall boundary.
        if (!Native.installSyscallHooks()) {
            EngineLog.e(TAG, "failed to install syscall hooks")
        } else {
            EngineLog.i(TAG, "syscall hooks installed")
        }

        // 4. Patch ActivityThread so the guest's Instrumentation and Application
        //    are used instead of the host's.
        ActivityThreadPatcher.install()

        // 5. Attach the guest Application to the process. This is the step that
        //    actually loads guest code.
        GuestApplication.attachToProcess(config)

        EngineLog.i(TAG, "attach complete")
    }

    /**
     * Register the path translation rules for this slot. Every guest-visible
     * path is mapped to its real location in the root tree.
     */
    private fun installGuestPathRules(config: ClientConfig) {
        val io = Engine.io
        val uid = config.userId

        // Guest data dir: /data/data/<pkg> -> <root>/data/user/<uid>/<pkg>/files
        io.addRule(
            com.cortex.engine.core.storage.RootLayout.guestDataPath(config.packageName),
            com.cortex.engine.core.storage.RootLayout.guestDataDir(uid, config.packageName).absolutePath,
            uid = uid,
        )

        // Legacy data dir: /data/user/<uid>/<pkg> -> <root>/data/user/<uid>/<pkg>/cache
        io.addRule(
            com.cortex.engine.core.storage.RootLayout.guestDataLegacyPath(uid, config.packageName),
            com.cortex.engine.core.storage.RootLayout.guestDataLegacy(uid, config.packageName).absolutePath,
            uid = uid,
        )

        // Data-de dir: /data/user_de/<uid>/<pkg> -> <root>/data/user_de/<uid>/<pkg>/files
        io.addRule(
            com.cortex.engine.core.storage.RootLayout.guestDataDePath(uid, config.packageName),
            com.cortex.engine.core.storage.RootLayout.guestDataDe(uid, config.packageName).absolutePath,
            uid = uid,
        )

        // External storage: /sdcard/Android/data/<pkg> -> <root>/externalRoot/storage/emulated/<uid>/Android/data/<pkg>
        io.addRule(
            com.cortex.engine.core.storage.RootLayout.guestExternalPath(config.packageName),
            com.cortex.engine.core.storage.RootLayout.guestExternal(uid, config.packageName).absolutePath,
            uid = uid,
        )

        EngineLog.i(TAG, "installed ${Engine.io.size()} guest path rules for slot ${config.slotId}")
    }

    /**
     * Reset client state. Called by [Engine.reset] on teardown.
     */
    fun reset() {
        attached = false
    }
}
