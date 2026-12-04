package com.snake.engine.core

import android.app.Activity
import android.app.job.JobParameters
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import com.snake.engine.api.EngineContract

/**
 * Behaviour behind every stub component.
 *
 * The stub classes themselves stay empty on purpose: everything they do is a
 * dispatch into this object, so a change in proxy semantics never requires
 * touching the generated slot classes.
 */
object ProxyBridge {

    private const val TAG = "Snake.ProxyBridge"

    // --- activities ---------------------------------------------------------

    fun onActivityCreate(activity: Activity, intent: Intent?) {
        Log.d(TAG, "activity create: ${activity.javaClass.simpleName} intent=${intent?.action}")
        // Guest activity launching lands here once the ART hook is in place (B2).
        if (intent == null) {
            activity.finish()
            return
        }
        dispatchIntent(activity, intent)
    }

    fun onActivityNewIntent(activity: Activity, intent: Intent) {
        Log.d(TAG, "new intent: ${intent.action} data=${intent.data}")
        dispatchIntent(activity, intent)
    }

    private fun dispatchIntent(activity: Activity, intent: Intent) {
        val target = intent.getStringExtra(EXTRA_TARGET_COMPONENT)
        if (target == null) {
            Log.d(TAG, "no guest target in intent, nothing to launch")
            return
        }
        Log.i(TAG, "guest target requested: $target")
    }

    // --- services -----------------------------------------------------------

    fun onBindService(intent: Intent?): IBinder? {
        if (intent == null) return null
        val guestService = intent.getStringExtra(EXTRA_TARGET_COMPONENT) ?: return null
        Log.i(TAG, "bind guest service: $guestService")
        return null
    }

    fun onStartJob(params: JobParameters?): Boolean {
        Log.d(TAG, "job start: params=$params")
        return false
    }

    // --- providers ----------------------------------------------------------

    fun onProviderCall(method: String, arg: String?, extras: Bundle?): Bundle? {
        return when (method) {
            EngineContract.METHOD_ATTACH -> handleAttach(extras)
            EngineContract.METHOD_PING -> EngineBundles.bundleOf(
                EngineContract.KEY_RESULT_CODE to EngineContract.RESULT_OK,
                "process" to Engine.processName,
                "role" to Engine.role.name,
            )
            else -> null
        }
    }

    private fun handleAttach(extras: Bundle?): Bundle? {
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

        Engine.onClientAttached(raw)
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

    internal const val EXTRA_TARGET_COMPONENT = "engine.extra.target_component"
}
