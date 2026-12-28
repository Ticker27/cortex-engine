package com.cortex.engine.core.activity

import android.app.Application
import android.content.Context
import com.cortex.engine.core.ClientConfig
import com.cortex.engine.core.Engine
import com.cortex.engine.core.EngineLog
import com.cortex.engine.core.apps.GuestClassLoaders
import com.cortex.engine.core.apps.PackageRepository

/**
 * Synthesizes the guest `Application` (B5b).
 *
 * A slot process declares no `Application` of its own — the framework builds
 * the stub's class (the host's `HostApp`, shared by every process of the APK)
 * *before* the engine is attached. The instrumentation is patched after
 * Application creation, so `Instrumentation.newApplication` can never hand the
 * framework a guest instance. [attachToProcess] does the job at attach time,
 * which is the earliest point the engine controls:
 *
 *  1. build the guest's Application from the engine index with the guest
 *     class loader;
 *  2. attach the process base context (the framework never will), then wrap
 *     it guest-owned — package, resources, data dirs, package manager;
 *  3. swap `ActivityThread.mInitialApplication` and `LoadedApk.mApplication`
 *     so the framework — and every guest activity's `getApplication()` —
 *     sees the guest object;
 *  4. run `onCreate` on the main thread (attach always dispatches there).
 *
 * Slot reuse needs no special case: the second attach in a live slot process
 * is ignored by [com.cortex.engine.core.ClientBootstrap], and the framework
 * short-circuits `LoadedApk.makeApplicationInner` once an Application exists.
 */
object GuestApplication {

    private const val TAG = "Cortex.GuestApp"

    @Volatile
    private var guest: Application? = null

    @Volatile
    private var guestPackage: String? = null

    @Volatile
    private var started = false

    /** True when [app] is the guest Application this process synthesized. */
    fun isGuest(app: Application?): Boolean = app !== null && app === guest

    /** The guest Application, once synthesized; null before the first launch. */
    fun currentOrNull(): Application? = guest

    fun packageName(): String? = guestPackage

    /**
     * Instantiates the guest Application class from the engine index.
     *
     * @return the guest Application, or null when the index has no entry or the
     *   class cannot be built — the caller then keeps the framework default so
     *   a broken manifest cannot brick the slot.
     */
    fun create(context: Context, packageName: String): Application? {
        synchronized(this) {
            val existing = guest
            if (existing != null && guestPackage == packageName) {
                EngineLog.i(TAG, "slot reuse: guest application already attached ($packageName)")
                return existing
            }

            val app = PackageRepository.find(packageName)
                ?: run {
                    EngineLog.e(TAG, "no index entry for $packageName, keeping framework default")
                    return null
                }

            val loader = try {
                GuestClassLoaders.loaderFor(context, app)
            } catch (t: Throwable) {
                EngineLog.e(TAG, "guest loader failed for $packageName", t)
                return null
            }

            val type = try {
                Class.forName(app.applicationClass, true, loader)
            } catch (t: Throwable) {
                EngineLog.e(TAG, "guest application class ${app.applicationClass} not found", t)
                return null
            }

            val instance = try {
                type.getDeclaredConstructor().newInstance() as Application
            } catch (t: Throwable) {
                EngineLog.e(TAG, "cannot instantiate ${app.applicationClass}", t)
                return null
            }

            guest = instance
            guestPackage = packageName
            EngineLog.i(
                TAG,
                "guest application created: ${app.applicationClass} -> ${instance.javaClass.name} " +
                    "(package=${app.packageName}, slot=${Engine.clientConfig?.slotId})",
            )
            return instance
        }
    }

    /**
     * Builds the guest Application and makes it the process's application.
     * Called from [com.cortex.engine.core.ClientBootstrap.attach] after the
     * instrumentation is patched; runs on the main thread.
     *
     * @return false when the guest Application could not be installed — the
     *   slot then runs with the framework's own Application (guest activities
     *   still work, but `getApplication()` returns the stub's object).
     */
    fun attachToProcess(context: Context, config: ClientConfig): Boolean {
        if (started) {
            EngineLog.i(TAG, "guest application already started, keeping it")
            return true
        }

        val app = create(context, config.packageName) ?: return false

        // The framework built the stub's Application before the engine was
        // attached, so this instance never got a base context. Attach the
        // process base once — ContextWrapper rejects a second call.
        // attachBaseContext is protected, so it goes through reflection, like
        // the mBase swap in GuestContext.
        runCatching {
            val method = Application::class.java
                .getDeclaredMethod("attachBaseContext", Context::class.java)
                .apply { isAccessible = true }
            method.invoke(app, context)
        }.onFailure { EngineLog.e(TAG, "guest attachBaseContext failed", it) }

        // Wrap the base context guest-owned before onCreate runs.
        GuestContext.wrapApplication(
            app,
            apkPath = config.sourceDir,
            packageName = config.packageName,
            dataDir = config.guestDataDir,
            guestApkPath = config.guestApkPath,
        )

        // Make the framework see the guest object.
        if (!ActivityThreadPatcher.swapApplication(app, context.packageName)) {
            EngineLog.e(TAG, "framework application swap failed, guest keeps stub application")
            return false
        }

        runCatching { app.onCreate() }
            .onFailure { EngineLog.e(TAG, "guest onCreate failed", it) }
        started = true
        EngineLog.i(TAG, "guest application attached and started: ${app.javaClass.name}")
        return true
    }

    internal fun reset() {
        synchronized(this) {
            guest = null
            guestPackage = null
            started = false
        }
    }
}
