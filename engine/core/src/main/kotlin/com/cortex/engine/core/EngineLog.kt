package com.cortex.engine.core

import android.util.Log

/**
 * Central logging. Every engine component logs through here so the tag and
 * prefix are consistent, and so a single switch can silence the engine in
 * production.
 *
 * Native-side messages arrive through [nativeLog]; Kotlin-side messages go
 * through the [log] family.
 */
object EngineLog {

    private const val TAG = "Cortex.Engine"

    var enabled: Boolean = true

    fun i(message: String) {
        if (enabled) Log.i(TAG, message)
    }

    fun w(message: String, tr: Throwable? = null) {
        if (enabled) {
            if (tr == null) Log.w(TAG, message) else Log.w(TAG, message, tr)
        }
    }

    fun e(message: String, tr: Throwable? = null) {
        if (enabled) {
            if (tr == null) Log.e(TAG, message) else Log.e(TAG, message, tr)
        }
    }

    fun d(message: String) {
        if (enabled) Log.d(TAG, message)
    }

    /**
     * Reverse channel from native code. Native log lines (from log.h macros)
     * are routed here so they appear in the same stream as Kotlin logs.
     * Called by [Native.nativeLog].
     */
    @Suppress("unused")
    fun nativeLog(level: Int, message: String) {
        when (level) {
            'I'.code -> i(message)
            'W'.code -> w(message)
            'E'.code -> e(message)
            else -> d(message)
        }
    }
}
