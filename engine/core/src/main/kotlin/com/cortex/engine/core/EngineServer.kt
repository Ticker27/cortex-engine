package com.cortex.engine.core

import android.content.Context
import com.cortex.engine.api.EngineContract
import com.cortex.engine.api.EngineServices
import com.cortex.engine.core.client.SlotManagerBinder
import com.cortex.engine.core.apps.PackageRepository

/**
 * The server side of the engine: lives in the `:engine` process and owns every
 * manager binder plus the slot control plane.
 *
 * Call flow:
 *
 * ```
 * EngineServer.start(context)
 *   ├─ register slot manager binder  →  EngineServices.SLOT_MANAGER
 *   ├─ register manager stubs        →  EngineServices.ALL (non-slot)
 *   └─ start DaemonService (keep-alive)
 * ```
 *
 * The manager stubs are placeholders that will be filled in as each manager is
 * implemented. The slot control plane is real: it wraps the pure
 * [com.cortex.engine.api.SlotAllocator] from `engine/api` and answers
 * acquire/release/stop/list over the binder.
 */
object EngineServer {

    private const val TAG = "Cortex.Server"

    @Volatile
    private var started: Boolean = false

    /** Start the server. Called by [Engine.install] in the SERVER role. */
    @Synchronized
    fun start(context: Context) {
        if (started) return

        val app = context.applicationContext

        // 1. Slot control plane — the real binder.
        val slotBinder = SlotManagerBinder(Engine.slots)
        Engine.registry.register(EngineServices.SLOT_MANAGER, slotBinder)

        // 2. Manager stubs. Each manager is registered under its canonical
        //    name; the stub answers a handshake so clients can verify the
        //    server is up before attempting a real call.
        for (name in EngineServices.ALL) {
            if (name == EngineServices.SLOT_MANAGER) continue
            Engine.registry.register(name, ManagerStub(name))
        }

        // 3. Keep the :engine process alive.
        //    DaemonService is declared in the stub manifest; starting it here
        //    brings the process to the foreground so OEM killers do not reap it.
        runCatching {
            val intent = android.content.Intent(app, Class.forName("com.cortex.engine.stub.DaemonService"))
            intent.setPackage(app.packageName)
            app.startService(intent)
        }.onFailure {
            EngineLog.w(TAG, "failed to start DaemonService", it)
        }

        started = true
        EngineLog.i(TAG, "server started: ${Engine.registry.names()}")
    }

    /** Teardown: unregister every manager and mark the server as stopped. */
    @Synchronized
    fun stop() {
        for (name in Engine.registry.names()) {
            Engine.registry.unregister(name)
        }
        started = false
        EngineLog.i(TAG, "server stopped")
    }

    fun isStarted(): Boolean = started

    /**
     * Minimal manager stub. Answers a ping so a client can verify the server
     * is alive and that the contract version matches. Real managers replace
     * this as they are implemented.
     */
    private class ManagerStub(private val name: String) {
        fun ping(): Bundle = EngineBundles.resultBundle(EngineContract.RESULT_OK).apply {
            putString(EngineContract.KEY_SERVICE_NAME, name)
        }
    }

    // Bundle is android.os.Bundle; import it lazily to avoid a top-level import
    // in a file that otherwise only touches the api package.
    private typealias Bundle = android.os.Bundle
}
