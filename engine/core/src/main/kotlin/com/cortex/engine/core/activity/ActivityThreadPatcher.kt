package com.cortex.engine.core.activity

import android.app.ActivityThread
import android.app.Application
import android.app.Instrumentation
import android.content.Context
import android.content.res.LoadedApk
import com.cortex.engine.core.EngineLog
import java.lang.reflect.Field

/**
 * Patches the process's `ActivityThread` to use the guest's Instrumentation
 * and Application instead of the host's.
 *
 * Call flow:
 *
 * ```
 * ClientBootstrap.attach(config)
 *   ├─ ActivityThreadPatcher.install()
 *   │    └─ patch mInstrumentation → EngineInstrumentation
 *   └─ GuestApplication.attachToProcess(config)
 *        └─ ActivityThreadPatcher.swapApplication(guestApp, wrapper)
 *             ├─ patch mInitialApplication → guestApp
 *             ├─ patch LoadedApk.mApplication → guestApp
 *             └─ patch LoadedApk.mActivityThread → (unchanged)
 * ```
 *
 * The patching is done via reflection on private fields. These fields are
 * stable across the API levels the engine targets (minSdk 28+); if a field
 * name changes, the patch fails loudly (logs an error) rather than silently
 * leaving the host Instrumentation in place, which would cause the guest to
 * run under the host's Instrumentation and fail immediately.
 */
object ActivityThreadPatcher {

    private const val TAG = "Cortex.Patcher"

    @Volatile
    private var instrumentationInstalled: Boolean = false

    /**
     * Install the [EngineInstrumentation] in place of the host's
     * Instrumentation.
     *
     * Must be called before the first Activity is created, so before
     * [GuestApplication.attachToProcess].
     */
    fun install() {
        if (instrumentationInstalled) return

        val thread = ActivityThread.currentActivityThread()
        val field = getDeclaredField(thread.javaClass, "mInstrumentation")
            ?: error("ActivityThread.mInstrumentation not found")
        field.isAccessible = true

        val engineInstrumentation = EngineInstrumentation(thread)
        field.set(thread, engineInstrumentation)

        instrumentationInstalled = true
        EngineLog.i(TAG, "installed EngineInstrumentation")
    }

    /**
     * Swap the host Application for the guest Application in every place the
     * system services look for the running application.
     */
    fun swapApplication(app: Application, wrapper: Context) {
        val thread = ActivityThread.currentActivityThread()

        // 1. ActivityThread.mInitialApplication
        setField(thread.javaClass, "mInitialApplication", thread, app)

        // 2. LoadedApk.mApplication — the loaded APK's application reference.
        //    There may be multiple LoadedApk objects (one per package); we
        //    swap the one that corresponds to the guest package.
        runCatching {
            val mPackagesField = getDeclaredField(thread.javaClass, "mPackages")
            if (mPackagesField != null) {
                mPackagesField.isAccessible = true
                @Suppress("UNCHECKED_CAST")
                val packages = mPackagesField.get(thread) as? java.util.Map<String, LoadedApk>
                packages?.values?.forEach { loadedApk ->
                    setField(loadedApk.javaClass, "mApplication", loadedApk, app)
                    setField(loadedApk.javaClass, "mActivityThread", loadedApk, thread)
                }
            }
        }.onFailure {
            EngineLog.w(TAG, "failed to patch LoadedApk.mApplication", it)
        }

        EngineLog.i(TAG, "swapped application to ${app.javaClass.name}")
    }

    /** Teardown: reset the patch state. Does not restore the original values. */
    internal fun reset() {
        instrumentationInstalled = false
    }

    // ---- reflection helpers ----------------------------------------------

    private fun getDeclaredField(cls: Class<*>, name: String): Field? {
        var current: Class<*>? = cls
        while (current != null && current != Any::class.java) {
            runCatching {
                return current.getDeclaredField(name)
            }
            current = current.superclass
        }
        return null
    }

    private fun setField(cls: Class<*>, name: String, target: Any, value: Any) {
        val field = getDeclaredField(cls, name)
            ?: run {
                EngineLog.w(TAG, "field $name not found on ${cls.name}")
                return
            }
        field.isAccessible = true
        field.set(target, value)
    }
}
