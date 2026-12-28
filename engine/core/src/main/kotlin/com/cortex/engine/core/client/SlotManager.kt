package com.cortex.engine.core.client

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.Parcel
import com.cortex.engine.api.EngineContract
import com.cortex.engine.api.ISlot
import com.cortex.engine.core.Engine
import com.cortex.engine.core.EngineLog
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Multi-slot control plane (B5b).
 *
 * The `:engine` process owns the [com.cortex.engine.core.Engine.slots] pool and
 * is the single authority for who occupies which slot: the host acquires a
 * slot before launching, a slot is released when its guest activity is
 * destroyed, and an explicit stop both releases and tells the slot process to
 * tear the guest down. Every process talks to the authority through
 * [SlotManagerBinder], never through its own private copy of the pool — two
 * processes with separate allocators is exactly how a slot gets double-booked.
 *
 * The wire contract is [EngineContract]: `acquire` mints a bearer token, and
 * `release`/`stop` must present it. A process that merely knows a slot's numeric
 * id cannot free or kill a slot it does not own.
 */

/** One slot as the control plane sees it. */
data class SlotState(
    val id: Int,
    val packageName: String?,
    val generation: Long,
) {
    val isFree: Boolean get() = packageName == null
}

/** Outcome of an acquire attempt, mirroring [com.cortex.engine.api.SlotResult]. */
sealed interface AcquireOutcome {
    data class Acquired(val slot: SlotState, val token: Long) : AcquireOutcome
    data object Busy : AcquireOutcome
    data object Invalid : AcquireOutcome
}

/**
 * Server side: answers `onTransact` directly, like every manager binder in this
 * project — the wire contract is [EngineContract], no AIDL codegen.
 */
class SlotManagerBinder : android.os.Binder() {

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        // The client writes the interface token (writeInterfaceToken exists on
        // every release); readInterfaceToken is not part of the API 35 stub, so
        // the token is not validated here — the explicit transaction codes are
        // the protocol.
        return when (code) {
            CODE_ACQUIRE -> acquire(data, reply)
            CODE_RELEASE -> release(data, reply)
            CODE_STOP -> stop(data, reply)
            CODE_LIST -> list(reply)
            else -> super.onTransact(code, data, reply, flags)
        }
    }

    private fun acquire(data: Parcel, reply: Parcel?): Boolean {
        val packageName = data.readString() ?: ""
        val requested = data.readInt()
        // 0 = mint a fresh token; any other value means re-entrant acquire.
        // The token is consumed from the parcel either way — the wire layout
        // is fixed by EngineContract.
        data.readLong()

        val result: AcquireOutcome = when {
            requested == -1 -> when (val r = Engine.slots.acquire(packageName)) {
                is com.cortex.engine.api.SlotResult.Acquired -> AcquireOutcome.Acquired(slotState(r.slot), r.slot.token)
                com.cortex.engine.api.SlotResult.NoFreeSlot -> AcquireOutcome.Busy
            }
            requested in 0 until Engine.SLOT_COUNT -> when (val r = Engine.slots.acquire(packageName, requested)) {
                is com.cortex.engine.api.SlotResult.Acquired -> AcquireOutcome.Acquired(slotState(r.slot), r.slot.token)
                com.cortex.engine.api.SlotResult.NoFreeSlot -> AcquireOutcome.Busy
            }
            else -> AcquireOutcome.Invalid
        }

        reply?.writeInt(resultCode(result))
        if (result is AcquireOutcome.Acquired) {
            // Must match SlotManagerClient.acquire and CODE_LIST: id, package, generation.
            reply?.writeInt(result.slot.id)
            reply?.writeString(result.slot.packageName)
            reply?.writeLong(result.slot.generation)
            // Token follows: release/stop require it, and the caller needs it
            // before the first guest activity is destroyed.
            reply?.writeLong(result.token)
        }
        EngineLog.i(TAG, "acquire $packageName (requested=$requested) -> $result")
        return true
    }

    private fun release(data: Parcel, reply: Parcel?): Boolean {
        val slotId = data.readInt()
        val token = data.readLong()
        if (slotId !in 0 until Engine.SLOT_COUNT) {
            reply?.writeInt(EngineContract.RESULT_SLOT_INVALID)
            return true
        }
        val ok = Engine.slots.release(slotId, token)
        EngineLog.i(TAG, "released slot $slotId ok=$ok")
        reply?.writeInt(if (ok) EngineContract.RESULT_OK else EngineContract.RESULT_SLOT_NOT_OWNER)
        return true
    }

    /**
     * Releases the slot and asks the slot process to destroy the guest
     * activity. The slot's own destroy handler then finds the slot already
     * free, so the release is idempotent.
     */
    private fun stop(data: Parcel, reply: Parcel?): Boolean {
        val slotId = data.readInt()
        val token = data.readLong()
        if (slotId !in 0 until Engine.SLOT_COUNT) {
            reply?.writeInt(EngineContract.RESULT_SLOT_INVALID)
            return true
        }
        val ok = Engine.slots.release(slotId, token)
        if (ok) notifySlotStop(slotId)
        EngineLog.i(TAG, "stopped slot $slotId ok=$ok")
        reply?.writeInt(if (ok) EngineContract.RESULT_OK else EngineContract.RESULT_SLOT_NOT_OWNER)
        return true
    }

    private fun list(reply: Parcel?): Boolean {
        val slots = Engine.slots.slots()
        reply?.writeInt(slots.size)
        slots.forEach { slot ->
            reply?.writeInt(slot.id)
            reply?.writeString(slot.packageName)
            reply?.writeLong(slot.generation)
        }
        return true
    }

    private fun notifySlotStop(slotId: Int) {
        val authority = EngineContract.proxyAuthority(Engine.context.packageName, slotId)
        runCatching {
            Engine.context.contentResolver.call(
                android.net.Uri.parse("content://$authority"),
                EngineContract.METHOD_SLOT_STOP,
                null,
                null,
            )
        }.onFailure { EngineLog.w(TAG, "slot $slotId stop notify failed: ${it.javaClass.simpleName}") }
    }

    private fun slotState(slot: ISlot): SlotState =
        SlotState(slot.id, slot.packageName, slot.generation)

    private fun resultCode(result: AcquireOutcome): Int = when (result) {
        is AcquireOutcome.Acquired -> EngineContract.RESULT_OK
        AcquireOutcome.Busy -> EngineContract.RESULT_SLOT_BUSY
        AcquireOutcome.Invalid -> EngineContract.RESULT_SLOT_INVALID
    }

    companion object {
        const val TAG = "Cortex.SlotMgr"
        const val DESCRIPTOR = "com.cortex.engine.SLOT"

        const val CODE_ACQUIRE = IBinder.FIRST_CALL_TRANSACTION
        const val CODE_RELEASE = CODE_ACQUIRE + 1
        const val CODE_STOP = CODE_ACQUIRE + 2
        const val CODE_LIST = CODE_ACQUIRE + 3
    }
}

/**
 * Client side: binds to the engine's control service and speaks the
 * [SlotManagerBinder] protocol. Used by the host before every launch and by a
 * slot process when its guest activity is destroyed.
 */
object SlotManagerClient {

    private const val TAG = "Cortex.SlotClient"

    /** Engine control service; lives in `engine/stub` and runs in `:engine`. */
    const val CONTROL_SERVICE = "com.cortex.engine.stub.EngineControlService"

    private val lock = Any()
    @Volatile
    private var binder: IBinder? = null
    @Volatile
    private var binding = false
    private var latch: CountDownLatch? = null
    private var connection: ServiceConnection? = null

    /**
     * Binds (once) and waits up to [timeoutMs] for the connection. Returns the
     * binder, or null when the service is unreachable.
     */
    fun awaitBound(context: Context, timeoutMs: Long = 5000): IBinder? {
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) {
                synchronized(lock) {
                    binder = service
                    binding = false
                    connection = null
                    latch?.countDown()
                    latch = null
                }
                EngineLog.i(TAG, "engine control service connected")
            }

            override fun onServiceDisconnected(name: ComponentName) {
                synchronized(lock) {
                    if (connection === this) {
                        binder = null
                        binding = false
                        connection = null
                        latch?.countDown()
                        latch = null
                    }
                }
                EngineLog.w(TAG, "engine control service disconnected")
            }
        }

        var bind = false
        var waitLatch: CountDownLatch? = null
        synchronized(lock) {
            binder?.let { return it }
            if (binding) {
                waitLatch = latch
            } else {
                binding = true
                connection = conn
                latch = CountDownLatch(1)
                waitLatch = latch
                bind = true
            }
        }

        if (bind) {
            val intent = Intent().setComponent(
                ComponentName(context.packageName, CONTROL_SERVICE),
            )
            val bound = runCatching {
                context.bindService(intent, conn, Context.BIND_AUTO_CREATE)
            }.isSuccess
            if (!bound) {
                synchronized(lock) {
                    if (connection === conn) {
                        binder = null
                        binding = false
                        connection = null
                        latch?.countDown()
                        latch = null
                    }
                }
                EngineLog.e(TAG, "bindService($CONTROL_SERVICE) failed")
                return null
            }
        }

        // Never hold [lock] while waiting: onServiceConnected needs the same
        // lock before it can count down this latch.
        waitLatch?.await(timeoutMs, TimeUnit.MILLISECONDS)
        return synchronized(lock) { binder }
    }

    fun unbind(context: Context) {
        val conn = synchronized(lock) {
            val current = connection
            connection = null
            binder = null
            binding = false
            latch?.countDown()
            latch = null
            current
        }
        if (conn != null) {
            runCatching { context.unbindService(conn) }
                .onFailure { EngineLog.w(TAG, "unbind failed: ${it.javaClass.simpleName}") }
        }
    }

    fun acquire(context: Context, packageName: String, slotId: Int = -1): AcquireOutcome {
        val binder = awaitBound(context) ?: return AcquireOutcome.Invalid
        return transact(binder, SlotManagerBinder.CODE_ACQUIRE, {
            writeString(packageName)
            writeInt(slotId)
            writeLong(0L)
        }) { reply ->
            when (val code = reply.readInt()) {
                EngineContract.RESULT_OK -> AcquireOutcome.Acquired(
                    SlotState(reply.readInt(), reply.readString(), reply.readLong()),
                    reply.readLong(),
                )
                EngineContract.RESULT_SLOT_BUSY -> AcquireOutcome.Busy
                else -> AcquireOutcome.Invalid
            }
        } ?: AcquireOutcome.Invalid
    }

    fun release(context: Context, slotId: Int, token: Long): Int {
        val binder = awaitBound(context) ?: return EngineContract.RESULT_SLOT_INVALID
        return transact(binder, SlotManagerBinder.CODE_RELEASE, {
            writeInt(slotId)
            writeLong(token)
        }) { reply -> reply.readInt() }
            ?: EngineContract.RESULT_SLOT_INVALID
    }

    fun stop(context: Context, slotId: Int, token: Long): Int {
        val binder = awaitBound(context) ?: return EngineContract.RESULT_SLOT_INVALID
        return transact(binder, SlotManagerBinder.CODE_STOP, {
            writeInt(slotId)
            writeLong(token)
        }) { reply -> reply.readInt() }
            ?: EngineContract.RESULT_SLOT_INVALID
    }

    fun list(context: Context): List<SlotState> {
        val binder = awaitBound(context) ?: return emptyList()
        return transact(binder, SlotManagerBinder.CODE_LIST, {}) { reply ->
            val count = reply.readInt()
            (0 until count).map {
                SlotState(reply.readInt(), reply.readString(), reply.readLong())
            }
        } ?: emptyList()
    }

    /**
     * Fire-and-forget release for the slot process: the destroy path must never
     * block the main thread on a binder handshake.
     */
    fun releaseAsync(context: Context, slotId: Int, token: Long) {
        Thread {
            val code = release(context.applicationContext, slotId, token)
            EngineLog.i(TAG, "async release slot $slotId -> $code")
        }.start()
    }

    private fun <T> transact(
        binder: IBinder,
        code: Int,
        write: Parcel.() -> Unit,
        read: (Parcel) -> T,
    ): T? = runCatching {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(SlotManagerBinder.DESCRIPTOR)
            write(data)
            binder.transact(code, data, reply, 0)
            read(reply)
        } finally {
            data.recycle()
            reply.recycle()
        }
    }.onFailure { EngineLog.e(TAG, "transact $code failed", it) }.getOrNull()
}
