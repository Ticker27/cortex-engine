package com.cortex.engine.core

import android.app.Activity
import android.app.job.JobParameters
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import com.cortex.engine.api.EngineContract
import com.cortex.engine.core.activity.ActivityThreadPatcher
import com.cortex.engine.core.activity.GuestIntent

/**
 * Behaviour behind every stub component.
 *
 * The stub classes themselves stay empty on purpose: everything they do is a
 * dispatch into this object, so a change in proxy semantics never requires
 * touching the generated slot classes.
 */
object ProxyBridge {

    private const val TAG = "Cortex.ProxyBridge"

    internal const val EXTRA_TARGET_COMPONENT = "engine.extra.target_component"
    internal const val EXTRA_SLOT_ID = "engine.extra.slot_id"

    // --- activities ---------------------------------------------------------

    /**
     * Reached only when the instrumentation did **not** swap the instance in.
     * With B2 installed, [com.cortex.engine.core.activity.EngineInstrumentation]
     * returns the guest activity and this method never runs.
     */
    fun onActivityCreate(activity: Activity, intent: Intent?) {
        val guest = GuestIntent.guestClass(intent)
        Log.i(TAG, "activity create: ${activity.javaClass.simpleName} guest=$guest " +
            "hook=${ActivityThreadPatcher.isInstalled()}")
        if (guest != null) {
            // Hook not installed in this process: keep the user informed instead
            // of showing a blank stub window.
            activity.finish()
            return
        }
        if (intent == null) {
            activity.finish()
        }
    }

    fun onActivityNewIntent(activity: Activity, intent: Intent) {
        Log.d(TAG, "new intent: ${intent.action} data=${intent.data}")
    }

    // --- services -----------------------------------------------------------

    fun onBindService(intent: Intent?): IBinder? {
        if (intent == null) return null
        Log.i(TAG, "bind guest service: ${intent.getStringExtra(EXTRA_TARGET_COMPONENT)}")
        return null
    }

    fun onStartJob(params: JobParameters?): Boolean {
        Log.d(TAG, "job start: params=$params")
        return false
    }

    // --- providers ----------------------------------------------------------

    fun onProviderCall(providerSlotId: Int, method: String, arg: String?, extras: Bundle?): Bundle? {
        return when (method) {
            EngineContract.METHOD_ATTACH -> handleAttach(providerSlotId, extras)
            EngineContract.METHOD_PING -> EngineBundles.bundleOf(
                EngineContract.KEY_RESULT_CODE to EngineContract.RESULT_OK,
                "process" to Engine.processName,
                "role" to Engine.role.name,
            )
            else -> null
        }
    }

    private fun handleAttach(providerSlotId: Int, extras: Bundle?): Bundle? {
        extras?.classLoader = ClientConfig::class.java.classLoader
        val raw = extras?.getParcelable(EngineContract.KEY_CLIENT_CONFIG) as? ClientConfig
        if (raw == null) {
            Log.e(TAG, "attach without config")
            return errorBundle(EngineContract.RESULT_BAD_REQUEST)
        }
        if (!raw.isValid()) {
            Log.e(TAG, "attach version mismatch: ${raw.contractVersion}")
            return errorBundle(EngineContract.RESULT_VERSION_MISMATCH)
        }
        if (raw.slotId != providerSlotId) {
            Log.e(TAG, "slot mismatch: provider=$providerSlotId config=${raw.slotId}")
            return errorBundle(EngineContract.RESULT_BAD_REQUEST)
        }

        val result = Engine.onClientAttached(raw)
        if (result != EngineContract.RESULT_OK) {
            Log.e(TAG, "attach rejected for ${raw.packageName}: result=$result")
            return errorBundle(result)
        }
        Log.i(TAG, "attached ${raw.packageName} to slot ${raw.slotId}")

        return EngineBundles.bundleOf(
            EngineContract.KEY_RESULT_CODE to EngineContract.RESULT_OK,
            EngineContract.KEY_CLIENT_BINDER to ClientBinder(raw),
        )
    }

    private fun errorBundle(code: Int): Bundle =
        EngineBundles.bundleOf(EngineContract.KEY_RESULT_CODE to code)

    // --- receivers ----------------------------------------------------------

    fun onBroadcastReceive(context: Context, intent: Intent, pending: BroadcastReceiver.PendingResult) {
        try {
            Log.d(TAG, "broadcast: ${intent.action}")
        } finally {
            pending.finish()
        }
    }
}
