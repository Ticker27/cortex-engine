package com.cortex.engine.core.activity

import android.app.Application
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

    /**
     * B5b: makes the guest Application the process's application.
     *
     * The framework builds the process Application (the stub's own class)
     * *before* the engine is attached — the instrumentation is patched after
     * Application creation, so `Instrumentation.newApplication` can never
     * hand back the guest instance. Instead, swap the two fields the framework
     * actually reads:
     *
     *  - `ActivityThread.mInitialApplication` — what `currentApplication()`
     *    returns;
     *  - `LoadedApk.mApplication` — what every later `makeApplicationInner`
     *    (and every activity's `attach`) returns, so `getApplication()` inside
     *    a guest activity resolves to the guest object.
     *
     * Both are non-final on the releases this targets; every step logs.
     */
    fun swapApplication(app: Application, packageName: String): Boolean {
        return try {
            val thread = currentActivityThread() ?: return logFailure("no ActivityThread for swap")

            val initial = activityThreadClass().getDeclaredField("mInitialApplication")
            initial.isAccessible = true
            initial.set(thread, app)
            EngineLog.i(TAG, "mInitialApplication -> ${app.javaClass.name}")

            val packagesField = activityThreadClass().getDeclaredField("mPackages")
            packagesField.isAccessible = true
            val packages = packagesField.get(thread) as? java.util.Map<*, *>
                ?: return logFailure("mPackages is not a map")

            val ref = packages[packageName] as? java.lang.ref.WeakReference<*>
                ?: return logFailure("no LoadedApk for $packageName")
            val loadedApk = ref.get() ?: return logFailure("LoadedApk for $packageName was collected")

            val appField = loadedApk.javaClass.getDeclaredField("mApplication")
            appField.isAccessible = true
            appField.set(loadedApk, app)
            EngineLog.i(TAG, "LoadedApk.mApplication -> ${app.javaClass.name}")
            true
        } catch (t: Throwable) {
            return logFailure("swap application failed: ${t.javaClass.simpleName}: ${t.message}")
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
