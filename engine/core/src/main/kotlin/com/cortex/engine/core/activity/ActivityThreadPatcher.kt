package com.cortex.engine.core.activity

import android.app.Instrumentation
import com.cortex.engine.core.EngineLog
import java.lang.reflect.Field

/**
 * Replaces ActivityThread.mInstrumentation with [EngineInstrumentation].
 *
 * This is the whole B2 mechanism: ActivityThread asks the framework for the
 * activity instance, and the framework asks the Instrumentation. Own that
 * object and the stub declared in the manifest never runs.
 */
object ActivityThreadPatcher {

    private const val TAG = "Cortex.AT"
    private const val ACTIVITY_THREAD = "android.app.ActivityThread"

    @Volatile
    private var installed = false

    @Volatile
    private var original: Instrumentation? = null

    fun isInstalled(): Boolean = installed

    fun originalInstrumentation(): Instrumentation? = original

    /**
     * @return true when the patched instrumentation is in place (already patched
     * counts as success).
     */
    fun install(): Boolean {
        if (installed) return true
        synchronized(this) {
            if (installed) return true
            try {
                val thread = currentActivityThread() ?: return logFailure("no ActivityThread")
                val field = activityThreadClass().getDeclaredField("mInstrumentation")
                field.isAccessible = true
                val current = field.get(thread) as? Instrumentation
                    ?: return logFailure("mInstrumentation is null")

                if (current is EngineInstrumentation) {
                    installed = true
                    return true
                }

                val proxy = EngineInstrumentation().also { it.inheritFrom(current) }
                field.set(thread, proxy)
                original = current
                LaunchRecordPatch.install(thread)
                installed = true
                EngineLog.i(TAG, "instrumentation replaced (${current.javaClass.name} -> engine)")
                return true
            } catch (t: Throwable) {
                return logFailure("patch failed: ${t.javaClass.simpleName}: ${t.message}")
            }
        }
    }

    fun restore(): Boolean {
        if (!installed) return true
        return try {
            val thread = currentActivityThread() ?: return false
            val base = original ?: return false
            val field = activityThreadClass().getDeclaredField("mInstrumentation")
            field.isAccessible = true
            field.set(thread, base)
            installed = false
            true
        } catch (t: Throwable) {
            EngineLog.w(TAG, "restore failed", t)
            false
        }
    }

    private fun activityThreadClass(): Class<*> = Class.forName(ACTIVITY_THREAD)

    private fun currentActivityThread(): Any? {
        val type = activityThreadClass()
        val method = type.getDeclaredMethod("currentActivityThread")
        method.isAccessible = true
        return method.invoke(null)
    }

    private fun logFailure(reason: String): Boolean {
        EngineLog.e(TAG, "cannot install instrumentation: $reason")
        return false
    }

    /** Exposed for the audit script and for diagnostics on device. */
    fun instrumentationFieldName(): String = "mInstrumentation"

    @Suppress("unused")
    private fun fieldsOf(type: Class<*>): List<String> =
        type.declaredFields.map(Field::getName)
}
