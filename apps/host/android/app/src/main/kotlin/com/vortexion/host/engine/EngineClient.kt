package com.vortexion.host.engine

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.util.Log

/**
 * Host-process Binder client for [VortexEngineService] (Phase 03).
 *
 * [ensureBound] blocks the calling thread until the :engine process is
 * connected (call it from a background thread only). Any disconnect, binder
 * death or bind timeout resets the pending state so the NEXT call retries
 * the bind from scratch — a dead first attempt must never wedge every later
 * call into a permanent timeout (device bug found 2026-12-27). Diagnostics
 * (attempt counts + last failure) are exposed via [diagnostics] and logcat
 * tag `VORTEXION` so a failed bind is explainable from the UI alone.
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
    private var bindAttempts = 0
    private var connectCount = 0
    private var disconnectCount = 0
    private var lastError: String? = null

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

    private fun handleDisconnectedLocked(reason: String) {
        service = null
        bound = false
        disconnectCount++
        lastError = reason
        lock.notifyAll()
    }

    private val deathRecipient = IBinder.DeathRecipient {
        synchronized(lock) {
            handleDisconnectedLocked("binder died (engine process gone)")
        }
        Log.w(TAG, "binder died")
        onDisconnected()
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder == null) {
                synchronized(lock) {
                    handleDisconnectedLocked("onServiceConnected with null binder")
                }
                return
            }
            val connected = IVortexEngineService.Stub.asInterface(binder)
            try {
                binder.linkToDeath(deathRecipient, 0)
            } catch (e: Exception) {
                Log.w(TAG, "linkToDeath failed (binder already dead?)", e)
            }
            runCatching { connected.registerCallback(eventCallback) }
                .onFailure { Log.w(TAG, "registerCallback failed", it) }
            synchronized(lock) {
                service = connected
                connectCount++
                lastError = null
                lock.notifyAll()
            }
            Log.i(TAG, "connected to engine service: $name")
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            synchronized(lock) {
                handleDisconnectedLocked("onServiceDisconnected $name")
            }
            Log.w(TAG, "service disconnected: $name")
            onDisconnected()
        }

        override fun onBindingDied(name: ComponentName?) {
            synchronized(lock) {
                handleDisconnectedLocked("onBindingDied $name")
            }
            Log.w(TAG, "binding died: $name")
            onDisconnected()
        }

        override fun onNullBinding(name: ComponentName?) {
            synchronized(lock) {
                handleDisconnectedLocked("onNullBinding $name (no binder)")
            }
            Log.w(TAG, "null binding: $name")
            onDisconnected()
        }
    }

    fun ensureBound(timeoutMs: Long = 5_000): IVortexEngineService? {
        synchronized(lock) {
            service?.let { return it }
            if (!bound) {
                bindAttempts++
                // Explicit component name: avoids loading VortexEngineService
                // class in the host process at all and removes any intent
                // resolution ambiguity.
                val intent = Intent().setComponent(
                    ComponentName(
                        appContext,
                        "com.vortexion.host.engine.VortexEngineService",
                    ),
                )
                bound = try {
                    appContext.bindService(intent, connection, Context.BIND_AUTO_CREATE)
                } catch (t: Throwable) {
                    lastError = "bindService threw ${t.javaClass.simpleName}: ${t.message}"
                    Log.w(TAG, lastError!!, t)
                    false
                }
                if (!bound) {
                    lastError = lastError
                        ?: "bindService returned false (component not found?)"
                    Log.w(TAG, "$lastError attempt=$bindAttempts")
                    return null
                }
                Log.i(TAG, "bind requested attempt=$bindAttempts")
            }
            val deadline = System.currentTimeMillis() + timeoutMs
            while (service == null) {
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0) break
                lock.wait(remaining)
            }
            if (service == null) {
                lastError = "bind timeout after ${timeoutMs}ms " +
                    "(attempt=$bindAttempts, no onServiceConnected)"
                Log.w(TAG, lastError!!)
                // Reset so the next call starts a fresh bind instead of
                // waiting forever on a request that will never complete.
                runCatching { appContext.unbindService(connection) }
                bound = false
            }
            return service
        }
    }

    fun diagnostics(): String = synchronized(lock) {
        "attempts=$bindAttempts connects=$connectCount disconnects=$disconnectCount " +
            "state=${if (service != null) "connected" else if (bound) "binding" else "unbound"} " +
            "lastError=${lastError ?: "-"}"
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

    companion object {
        private const val TAG = "VORTEXION"
    }
}
