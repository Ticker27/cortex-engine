package com.cortex.engine.core.activity

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.ContextThemeWrapper
import android.content.pm.ApplicationInfo
import android.content.res.AssetManager
import android.content.res.Resources
import android.util.Log
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Gives the guest activity its own identity: package name, resources, asset
 * manager, class loader and data directories.
 *
 * Until this existed the guest ran on the host's `Context`, so `getPackageName()`
 * returned the host and every `R.` lookup resolved against the host APK. The
 * wrapper is installed in `Instrumentation.callActivityOnCreate`, which is the
 * last point where `mBase` can be replaced before the guest's `onCreate` runs.
 */
object GuestContext {

    private const val TAG = "Cortex.GuestContext"

    private val resourceCache = ConcurrentHashMap<String, Resources>()

    /**
     * @return true when the activity now sees the guest context. Failures are
     * logged and leave the host context in place — a guest that starts with the
     * wrong resources is worse than one that refuses to start.
     */
    fun wrap(activity: Activity, apkPath: String, packageName: String, dataDir: String): Boolean {
        if (apkPath.isEmpty()) return false

        val resources = resourceCache.getOrPut(apkPath) { buildResources(apkPath) } ?: return false
        val loader = GuestClassLoadersBridge.loaderFor(apkPath, dataDir)

        val base = activity.baseContext
        val wrapper = GuestContextWrapper(
            base = base,
            packageName = packageName,
            resources = resources,
            classLoader = loader,
            dataDir = dataDir,
        )

        return try {
            // attachBaseContext is protected on ContextThemeWrapper; reflection is
            // the only way to adopt a context after ActivityThread.attach().
            val attach = ContextThemeWrapper::class.java
                .getDeclaredMethod("attachBaseContext", Context::class.java)
                .apply { isAccessible = true }
            attach.invoke(activity, wrapper)
            Log.i(TAG, "guest context attached: $packageName")
            true
        } catch (t: Throwable) {
            Log.e(TAG, "attachBaseContext failed", t)
            false
        }
    }

    private fun buildResources(apkPath: String): Resources? {
        val host = com.cortex.engine.core.Engine.context
        return try {
            val assetManager = AssetManager::class.java
                .getDeclaredConstructor()
                .newInstance()
            val addAssetPath = AssetManager::class.java
                .getDeclaredMethod("addAssetPath", String::class.java)
                .apply { isAccessible = true }
            val cookie = addAssetPath.invoke(assetManager, apkPath) as? Int ?: 0
            if (cookie == 0) {
                Log.e(TAG, "addAssetPath returned 0 for $apkPath")
                return null
            }
            Resources(assetManager, host.resources.displayMetrics, host.resources.configuration)
        } catch (t: Throwable) {
            Log.e(TAG, "cannot build resources for $apkPath", t)
            null
        }
    }

    /** Bridges to the loader cache without making this file depend on its internals. */
    private object GuestClassLoadersBridge {
        fun loaderFor(apkPath: String, dataDir: String): ClassLoader =
            com.cortex.engine.core.apps.GuestClassLoaders.loaderFor(null, apkPath, dataDir, "$dataDir/lib")
    }
}

/**
 * The `Context` a guest activity sees.
 *
 * Only the calls a guest actually uses are overridden; everything else stays the
 * framework's implementation, so we are not re-implementing `Context`.
 */
private class GuestContextWrapper(
    base: Context,
    private val packageName: String,
    private val resources: Resources,
    private val classLoader: ClassLoader,
    private val dataDir: String,
) : ContextWrapper(base) {

    private val guestAppInfo: ApplicationInfo by lazy {
        ApplicationInfo().apply {
            packageName = this@GuestContextWrapper.packageName
            sourceDir = this@GuestContextWrapper.dataDir
            dataDir = this@GuestContextWrapper.dataDir
        }
    }

    override fun getPackageName(): String = packageName

    override fun getOpPackageName(): String = packageName

    override fun getResources(): Resources = resources

    override fun getAssets(): AssetManager = resources.assets

    override fun getClassLoader(): ClassLoader = classLoader

    override fun getApplicationInfo(): ApplicationInfo = guestAppInfo

    override fun getFilesDir(): File = File(dataDir, "files").apply { mkdirs() }

    override fun getCacheDir(): File = File(dataDir, "cache").apply { mkdirs() }

    override fun getCodeCacheDir(): File = File(dataDir, "code_cache").apply { mkdirs() }
}
