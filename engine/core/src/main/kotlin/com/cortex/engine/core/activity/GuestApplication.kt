package com.cortex.engine.core.activity

import android.app.Application
import android.content.Context
import android.os.Build
import com.cortex.engine.core.ClientConfig
import com.cortex.engine.core.Engine
import com.cortex.engine.core.EngineLog
import com.cortex.engine.core.apps.GuestClassLoaders

/**
 * Creates and attaches the guest Application object to the slot process.
 *
 * Call flow:
 *
 * ```
 * ClientBootstrap.attach(config)
 *   └─ GuestApplication.attachToProcess(config)
 *       ├─ load guest Application class from the frozen APK
 *       ├─ instantiate it (no-arg constructor)
 *       ├─ call attachBaseContext(GuestContextWrapper)
 *       ├─ swap Application into ActivityThread / LoadedApk
 *       └─ call onCreate()
 * ```
 *
 * The guest Application is a real object loaded from the guest APK's dex. It
 * is not a subclass of any host class — it is the guest's own Application class,
 * loaded by the guest class loader. The host only provides the Context
 * wrapper and the Instrumentation patch that make the guest believe it is
 * running in its own process.
 */
object GuestApplication {

    private const val TAG = "Cortex.GuestApp"

    @Volatile
    var guestApplication: Application? = null
        internal set

    /**
     * Attach the guest Application to the current process.
     *
     * [config] is the payload from the server; it tells us which APK to load
     * and which package the guest believes it is.
     */
    fun attachToProcess(config: ClientConfig) {
        val existing = guestApplication
        if (existing != null) {
            EngineLog.w(TAG, "guest application already attached, ignoring")
            return
        }

        // 1. Load the guest Application class from the frozen APK.
        val classLoader = GuestClassLoaders.loaderFor(config)
        val appClassName = readApplicationClassName(classLoader, config)
        val appClass = classLoader.loadClass(appClassName)

        // 2. Instantiate the guest Application.
        val app = appClass.getDeclaredConstructor().newInstance() as Application
        guestApplication = app

        // 3. Wrap the base context so the guest sees its own package.
        val baseContext = Engine.context
        val wrapper = GuestContextWrapper(baseContext, config)

        // 4. attachBaseContext — this is where the guest sets up its own
        //    state. We pass the wrapper so the guest sees its own package name.
        app.attachBaseContext(wrapper)

        // 5. Swap the Application into ActivityThread / LoadedApk so the system
        //    services see the guest Application, not the host Application.
        ActivityThreadPatcher.swapApplication(app, wrapper)

        // 6. onCreate — the guest's own setup.
        runCatching { app.onCreate() }.onFailure {
            EngineLog.e(TAG, "guest onCreate failed", it)
        }

        EngineLog.i(TAG, "guest application attached: ${appClassName} for ${config.packageName}")
    }

    /**
     * Read the guest Application class name from the APK's AndroidManifest.xml.
     *
     * We use PackageManager to read the manifest of the frozen APK, which is
     * registered in the engine index. This avoids parsing the binary AXML
     * directly.
     */
    private fun readApplicationClassName(classLoader: ClassLoader, config: ClientConfig): String {
        return runCatching {
            val pm = Engine.context.packageManager
            val info = pm.getApplicationInfo(config.packageName, 0)
            info.className ?: "android.app.Application"
        }.getOrElse {
            EngineLog.w(TAG, "failed to read application class name, using default", it)
            "android.app.Application"
        }
    }

    /** Teardown: drop the guest Application reference. */
    internal fun reset() {
        guestApplication = null
    }
}
