package com.cortex.engine.core

import android.os.IBinder
import android.util.Log
import com.cortex.engine.api.EngineServices

/**
 * Server-process bootstrap: every manager binder is registered exactly once.
 *
 * Managers are Binder objects that answer `onTransact` directly rather than
 * AIDL stubs — the wire contract lives in [com.cortex.engine.api.EngineContract]
 * and a new manager needs no codegen.
 */
object EngineServer {

    private const val TAG = "Cortex.EngineServer"

    @Volatile
    private var started: Boolean = false

    fun start(context: android.content.Context) {
        if (started) return
        synchronized(this) {
            if (started) return

            EngineServices.ALL.forEach { name ->
                // B5b: the slot control plane is a real manager binder, not a
                // ping stub — it answers acquire/release/stop/list.
                val binder = if (name == EngineServices.SLOT_MANAGER) {
                    com.cortex.engine.core.client.SlotManagerBinder()
                } else {
                    PingBinder(name)
                }
                val ok = Engine.registry.register(name, binder)
                Log.i(TAG, "register $name -> $ok (${binder.javaClass.simpleName})")
            }
            started = true
        }
    }

    fun stop() {
        synchronized(this) {
            EngineServices.ALL.forEach { Engine.registry.unregister(it) }
            started = false
        }
    }

    /**
     * Minimal binder used to prove the resolve path end-to-end.
     *
     * Code 1 returns [owner]: from the caller's side that is enough to verify it
     * reached the server process instead of a same-process shortcut.
     */
    class PingBinder(private val owner: String) : android.os.Binder() {

        override fun onTransact(code: Int, data: android.os.Parcel, reply: android.os.Parcel?, flags: Int): Boolean {
            return when (code) {
                CODE_PING -> {
                    reply?.writeInt(android.os.Process.myPid())
                    reply?.writeString(owner)
                    reply?.writeString(Engine.processName)
                    true
                }
                else -> super.onTransact(code, data, reply, flags)
            }
        }

        companion object {
            const val CODE_PING = IBinder.FIRST_CALL_TRANSACTION
            const val DESCRIPTOR = "com.cortex.engine.PING"
        }
    }
}
