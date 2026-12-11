package com.cortex.engine.core.activity

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Resources
import android.util.Log
import com.cortex.engine.core.ClientConfig
import com.cortex.engine.core.apps.GuestClassLoaders

/**
 * Runs the guest `Application` inside the slot process.
 *
 * A virtual app is not "attached" until the guest's own Application has been
 * constructed: Unity-class games call `System.loadLibrary(...)` there and cache
 * JNI handles, so skipping it leaves the activity with native methods that have
 * no implementation ("UnsatisfiedLinkError ... Java_qwerty_").
 */
object GuestApplication {

    private const val TAG = "Cortex.GuestApp"
    private var installed: Application? = null

    /**
     * Creates and attaches the guest Application **without** calling onCreate.
     *
     * Android binds an application in three steps: attach, install content
     * providers, then `Application.onCreate`. Games rely on that order — a
     * provider is where their native libraries are mapped — so the same order is
     * reproduced here.
     */
    fun prepare(base: Context, config: ClientConfig) {
        if (installed != null) return
        val className = runCatching {
            base.packageManager.getApplicationInfo(config.packageName, 0).className
        }.getOrNull()
        if (className.isNullOrEmpty()) {
            Log.i(TAG, "guest declares no custom Application")
            return
        }

        val loader = GuestClassLoaders.loaderFor(
            null, config.sourceDir, config.dataDir, config.nativeLibDir,
        )
        val resources = GuestContext.resourcesFor(config.sourceDir)
        val guestContext = GuestAppContext(base, config, loader, resources)

        val application = runCatching {
            val cls = Class.forName(className, true, loader)
            val instance = cls.getDeclaredConstructor().newInstance() as Application
            val attach = Application::class.java.getDeclaredMethod("attach", Context::class.java)
                .apply { isAccessible = true }
            attach.invoke(instance, guestContext)
            instance
        }.onFailure { Log.e(TAG, "guest Application failed: $className", it) }.getOrNull()

        installed = application
        if (application != null) bindToProcess(application)
        Log.i(TAG, "guest Application: $className -> ${if (application != null) "attached" else "failed"}")
    }

    /** Step 3 of the bind: `Application.onCreate`. */
    fun start() {
        val application = installed ?: return
        runCatching { application.onCreate() }
            .onSuccess { Log.i(TAG, "Application.onCreate: ${application.javaClass.name}") }
            .onFailure { Log.e(TAG, "Application.onCreate failed", it) }
    }

    fun current(): Application? = installed

    /**
     * VA core: `ActivityThread.mInitialApplication` is what `getApplication()`
     * and `ActivityThread.getApplication()` return. Without it the guest's own
     * activities receive `null`/the host application.
     */
    private fun bindToProcess(application: Application) {
        runCatching {
            val threadClass = Class.forName("android.app.ActivityThread")
            val thread = threadClass.getDeclaredMethod("currentActivityThread")
                .apply { isAccessible = true }
                .invoke(null) ?: return@runCatching
            val field = threadClass.getDeclaredField("mInitialApplication")
                .apply { isAccessible = true }
            field.set(thread, application)
            Log.i(TAG, "mInitialApplication = ${application.javaClass.name}")
        }.onFailure { Log.w(TAG, "cannot set mInitialApplication", it) }
    }

    internal fun reset() { installed = null }
}

private class GuestAppContext(
    base: Context,
    private val config: ClientConfig,
    private val loader: ClassLoader,
    private val resources: Resources?,
) : ContextWrapper(base) {

    private val appInfo by lazy {
        android.content.pm.ApplicationInfo().apply {
            packageName = config.packageName
            sourceDir = config.sourceDir
            publicSourceDir = config.sourceDir
            dataDir = config.dataDir
            nativeLibraryDir = config.nativeLibDir
        }
    }

    override fun getPackageName(): String = config.packageName
    override fun getOpPackageName(): String = config.packageName
    override fun getClassLoader(): ClassLoader = loader
    override fun getResources(): Resources = resources ?: super.getResources()
    override fun getAssets(): AssetManager = getResources().assets
    override fun getApplicationInfo(): android.content.pm.ApplicationInfo = appInfo
    override fun getDataDir(): java.io.File = java.io.File(config.dataDir)
    override fun getFilesDir(): java.io.File = java.io.File(config.dataDir, "files")
    override fun getCacheDir(): java.io.File = java.io.File(config.dataDir, "cache")
    override fun getCodeCacheDir(): java.io.File = java.io.File(config.dataDir, "code_cache")
    override fun getNoBackupFilesDir(): java.io.File = java.io.File(config.dataDir, "no_backup")
}
