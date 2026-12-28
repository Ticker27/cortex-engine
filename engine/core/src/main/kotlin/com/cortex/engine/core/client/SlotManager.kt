package com.cortex.engine.core.client

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.IBinder
import com.cortex.engine.api.EngineContract
import com.cortex.engine.api.EngineServices
import com.cortex.engine.api.ISlot
import com.cortex.engine.api.ISlotAllocator
import com.cortex.engine.core.EngineBundles
import com.cortex.engine.core.EngineLog
import com.cortex.engine.core.EngineServer
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The slot control plane: server-side binder + client-side proxy.
 *
 * **Server side** ([SlotManagerBinder]): lives in the `:engine` process,
 * registered under [EngineServices.SLOT_MANAGER]. It answers
 * acquire/release/stop/list by delegating to the pure
 * [com.cortex.engine.api.SlotAllocator] owned by [Engine.slots].
 *
 * **Client side** ([SlotManagerClient]): binds to the `EngineControlService`
 * in the `:engine` process and calls the same transaction codes. Every
 * call is synchronous — the control plane is not a hot path, and
 * synchronous calls make the success/failure boundary obvious.
 *
 * Transaction layout (see [EngineContract] for the full field order):
 *
 * ```
 * acquire:  data = package(String), requestedSlot(Int), token(Long, 0 = mint)
 *           reply = code(Int), slotId(Int), package(String), generation(Long), token(Long)
 * release:  data = slotId(Int), token(Long)          reply = code(Int)
 * stop:     data = slotId(Int), token(Long)          reply = code(Int)
 * list:     data = (empty)                           reply = count(Int), then count × {slotId, package, generation}
 * ```
 */

// =====================================================================
// Server side
// =====================================================================

/**
 * Server-side binder for the slot control plane.
 *
 * Answers `onTransact` directly (no AIDL stub generation). The transaction
 * codes are [EngineContract.CODE_SLOT_*]; data and reply are [Bundle]s.
 */
class SlotManagerBinder(
    private val allocator: ISlotAllocator,
) : IBinder {

    private val tag = "Cortex.SlotBinder"

    override fun asBinder(): IBinder = this

    override fun onTransact(code: Int, data: Bundle, reply: Bundle?, flags: Int): Boolean {
        if (reply == null) return false

        when (code) {
            EngineContract.CODE_SLOT_ACQUIRE -> handleAcquire(data, reply)
            EngineContract.CODE_SLOT_RELEASE -> handleRelease(data, reply)
            EngineContract.CODE_SLOT_STOP -> handleStop(data, reply)
            EngineContract.CODE_SLOT_LIST -> handleList(reply)
            else -> {
                reply.putInt(EngineContract.KEY_RESULT_CODE, EngineContract.RESULT_BAD_REQUEST)
                return false
            }
        }
        return true
    }

    private fun handleAcquire(data: Bundle, reply: Bundle) {
        val packageName = data.getString(EngineContract.KEY_SLOT_PACKAGE) ?: ""
        val requestedSlot = data.getInt(EngineContract.KEY_SLOT_ID, EngineContract.REQUESTED_SLOT_ANY)

        val result = if (requestedSlot == EngineContract.REQUESTED_SLOT_ANY) {
            allocator.acquire(packageName)
        } else {
            allocator.acquire(packageName, requestedSlot)
        }

        when (result) {
            is com.cortex.engine.api.SlotResult.Acquired -> {
                val slot = result.slot
                reply.putInt(EngineContract.KEY_RESULT_CODE, EngineContract.RESULT_OK)
                reply.putInt(EngineContract.KEY_SLOT_ID, slot.id)
                reply.putString(EngineContract.KEY_SLOT_PACKAGE, slot.packageName)
                reply.putLong(EngineContract.KEY_SLOT_TOKEN, slot.token)
                reply.putLong(EngineContract.KEY_SLOT_STATE, slot.generation)
                EngineLog.i(tag, "acquired slot ${slot.id} for $packageName (token=${slot.token})")
            }
            com.cortex.engine.api.SlotResult.NoFreeSlot -> {
                reply.putInt(EngineContract.KEY_RESULT_CODE, EngineContract.RESULT_SLOT_BUSY)
                EngineLog.w(tag, "no free slot for $packageName")
            }
        }
    }

    private fun handleRelease(data: Bundle, reply: Bundle) {
        val slotId = data.getInt(EngineContract.KEY_SLOT_ID)
        val token = data.getLong(EngineContract.KEY_SLOT_TOKEN)

        val ok = allocator.release(slotId, token)
        reply.putInt(
            EngineContract.KEY_RESULT_CODE,
            if (ok) EngineContract.RESULT_OK else EngineContract.RESULT_SLOT_NOT_OWNER,
        )
        EngineLog.i(tag, "release slot $slotId -> $ok")
    }

    private fun handleStop(data: Bundle, reply: Bundle) {
        val slotId = data.getInt(EngineContract.KEY_SLOT_ID)
        val token = data.getLong(EngineContract.KEY_SLOT_TOKEN)

        val ok = allocator.release(slotId, token)
        reply.putInt(
            EngineContract.KEY_RESULT_CODE,
            if (ok) EngineContract.RESULT_OK else EngineContract.RESULT_SLOT_NOT_OWNER,
        )
        EngineLog.i(tag, "stop slot $slotId -> $ok")
    }

    private fun handleList(reply: Bundle) {
        val slots = allocator.slots()
        reply.putInt(EngineContract.KEY_RESULT_CODE, EngineContract.RESULT_OK)
        reply.putInt("count", slots.size)
        val states = ArrayList<Bundle>()
        slots.forEach { slot ->
            val b = Bundle()
            b.putInt(EngineContract.KEY_SLOT_ID, slot.id)
            b.putString(EngineContract.KEY_SLOT_PACKAGE, slot.packageName)
            b.putLong(EngineContract.KEY_SLOT_STATE, slot.generation)
            states.add(b)
        }
        reply.putParcelableArrayList(EngineContract.KEY_SLOT_STATES, states)
    }
}

// =====================================================================
// Client side
// =====================================================================

/**
 * Client-side proxy for the slot control plane.
 *
 * Binds to the `EngineControlService` in the `:engine` process and calls the
 * same transaction codes that [SlotManagerBinder] answers.
 */
class SlotManagerClient(context: Context) {

    private val tag = "Cortex.SlotClient"
    private val appContext = context.applicationContext

    @Volatile
    private var binder: IBinder? = null

    /**
     * Bind to the EngineControlService. Call this before any operation.
     *
     * The service is declared in the stub manifest under the `:engine`
     * process, so binding to it connects to the server process.
     */
    fun connect(): Boolean {
        val component = ComponentName(
            appContext.packageName,
            "com.cortex.engine.stub.EngineControlService",
        )
        val intent = Intent().setComponent(component)
        return runCatching {
            appContext.bindService(intent, object : android.content.ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                    binder = service
                    EngineLog.i(tag, "connected to slot manager")
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    binder = null
                    EngineLog.w(tag, "disconnected from slot manager")
                }
            }, android.content.Context.BIND_AUTO_CREATE)
        }.getOrDefault(false)
    }

    /**
     * Acquire a slot for [packageName].
     *
     * @return the acquired [SlotState] on success, or null when the pool is
     *         full.
     */
    fun acquire(packageName: String, requestedSlot: Int = EngineContract.REQUESTED_SLOT_ANY): AcquiredSlot? {
        val binder = binder ?: run {
            EngineLog.e(tag, "not connected")
            return null
        }

        val data = Bundle().apply {
            putString(EngineContract.KEY_SLOT_PACKAGE, packageName)
            putInt(EngineContract.KEY_SLOT_ID, requestedSlot)
            putLong(EngineContract.KEY_SLOT_TOKEN, 0L)
        }
        val reply = Bundle()
        if (!binder.transact(EngineContract.CODE_SLOT_ACQUIRE, data, reply, 0)) {
            EngineLog.e(tag, "acquire transaction failed")
            return null
        }

        val code = reply.getInt(EngineContract.KEY_RESULT_CODE)
        if (code != EngineContract.RESULT_OK) {
            EngineLog.w(tag, "acquire failed: code=$code")
            return null
        }

        return AcquiredSlot(
            slotId = reply.getInt(EngineContract.KEY_SLOT_ID),
            packageName = reply.getString(EngineContract.KEY_SLOT_PACKAGE) ?: "",
            token = reply.getLong(EngineContract.KEY_SLOT_TOKEN),
            generation = reply.getLong(EngineContract.KEY_SLOT_STATE),
        )
    }

    /**
     * Release a slot. @return true when the token matched.
     */
    fun release(slotId: Int, token: Long): Boolean {
        val binder = binder ?: return false
        val data = Bundle().apply {
            putInt(EngineContract.KEY_SLOT_ID, slotId)
            putLong(EngineContract.KEY_SLOT_TOKEN, token)
        }
        val reply = Bundle()
        if (!binder.transact(EngineContract.CODE_SLOT_RELEASE, data, reply, 0)) return false
        return reply.getInt(EngineContract.KEY_RESULT_CODE) == EngineContract.RESULT_OK
    }

    /**
     * Stop a slot (same as release from the allocator's perspective, but
     * signals the client process to tear down).
     */
    fun stop(slotId: Int, token: Long): Boolean {
        val binder = binder ?: return false
        val data = Bundle().apply {
            putInt(EngineContract.KEY_SLOT_ID, slotId)
            putLong(EngineContract.KEY_SLOT_TOKEN, token)
        }
        val reply = Bundle()
        if (!binder.transact(EngineContract.CODE_SLOT_STOP, data, reply, 0)) return false
        return reply.getInt(EngineContract.KEY_RESULT_CODE) == EngineContract.RESULT_OK
    }

    /**
     * List all slot states.
     */
    fun list(): List<SlotState> {
        val binder = binder ?: return emptyList()
        val reply = Bundle()
        if (!binder.transact(EngineContract.CODE_SLOT_LIST, Bundle(), reply, 0)) return emptyList()

        val states = reply.getParcelableArrayList<Bundle>(EngineContract.KEY_SLOT_STATES) ?: return emptyList()
        return states.map { b ->
            SlotState(
                slotId = b.getInt(EngineContract.KEY_SLOT_ID),
                packageName = b.getString(EngineContract.KEY_SLOT_PACKAGE),
                generation = b.getLong(EngineContract.KEY_SLOT_STATE),
            )
        }
    }

    fun disconnect() {
        runCatching {
            val component = ComponentName(
                appContext.packageName,
                "com.cortex.engine.stub.EngineControlService",
            )
            appContext.unbindService(object : android.content.ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, service: IBinder?) {}
                override fun onServiceDisconnected(name: ComponentName?) {}
            })
        }
        binder = null
    }

    /**
     * Fire-and-forget release: used by the ProxyBridge when a guest Activity
     * is destroyed, where the caller must not block on the binder reply.
     */
    companion object {
        fun releaseAsync(context: Context, slotId: Int, token: Long) {
            val client = SlotManagerClient(context.applicationContext)
            if (!client.connect()) {
                EngineLog.w("Cortex.SlotClient", "releaseAsync: cannot connect for slot $slotId")
                return
            }
            Thread {
                client.release(slotId, token)
                client.disconnect()
            }.start()
        }
    }
}

/** Result of a successful acquire. */
data class AcquiredSlot(
    val slotId: Int,
    val packageName: String,
    val token: Long,
    val generation: Long,
) {
    val slot: ISlot get() = TODO("slot object is owned by the server; the client only holds the token")
}

/** Slot state as seen by the client. */
data class SlotState(
    val slotId: Int,
    val packageName: String?,
    val generation: Long,
) {
    val isFree: Boolean get() = packageName == null
}
