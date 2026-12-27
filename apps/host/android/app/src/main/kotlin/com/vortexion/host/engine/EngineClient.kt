package com.vortexion.host.engine

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.RemoteException

/**
 * Host-process Binder client for [VortexEngineService] (Phase 03).
 *
 * [ensureBound] blocks the calling thread until the :engine process is
 * connected (call it from a background thread only). Binder death clears the
 * cached service and reports through [onDisconnected]; the next call rebinds.
 * Events arrive on [eventCallback] and are forwarded to the UI by the caller.
 */
class EngineClient(
    context: Context,
    private val onEvent: (eventType: String, detail: String, sequence: Long) -> Unit,
    private val onDisconnected: () -> Unit,
) {
    private val appContext: Context = context.applicationContext
    private val lock = Object()
    private var service: IVortexEngineService? = null
    private var bound = false

    private val eventCallback = object : IVortexEventCallback.Stub() {
        override fun onEvent(
            eventType: String?,
            detail: String?,
            sequence: Long,
            timestampMonotonicNanos: Long,
        ) {
            onEvent(eventType ?: "UNKNOWN", detail ?: "", sequence)
        }
    }

    private val deathRecipient = IBinder.DeathRecipient {
        synchronized(lock) {
            service = null
            lock.notifyAll()
        }
        onDisconnected()
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder == null) return
            val connected = IVortexEngineService.Stub.asInterface(binder)
            try {
                binder.linkToDeath(deathRecipient, 0)
            } catch (e: RemoteException) {
                // Binder already dead; onBindingDied/disconnect will follow.
            }
            runCatching { connected.registerCallback(eventCallback) }
            synchronized(lock) {
                service = connected
                lock.notifyAll()
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            synchronized(lock) {
                service = null
                lock.notifyAll()
            }
            onDisconnected()
        }
    }

    fun ensureBound(timeoutMs: Long = 5_000): IVortexEngineService? {
        synchronized(lock) {
            service?.let { return it }
            if (!bound) {
                val intent = Intent(appContext, VortexEngineService::class.java)
                bound = appContext.bindService(intent, connection, Context.BIND_AUTO_CREATE)
            }
            if (!bound) return null
            val deadline = System.currentTimeMillis() + timeoutMs
            while (service == null) {
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0) break
                lock.wait(remaining)
            }
            return service
        }
    }

    fun unbind() {
        synchronized(lock) {
            service = null
            if (bound) {
                runCatching { appContext.unbindService(connection) }
                bound = false
            }
            lock.notifyAll()
        }
    }
}
