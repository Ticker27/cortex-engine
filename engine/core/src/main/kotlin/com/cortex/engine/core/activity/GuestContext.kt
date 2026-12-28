package com.cortex.engine.core.activity

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.AssetManager
import android.content.res.Resources
import com.cortex.engine.core.Engine
import com.cortex.engine.core.EngineLog
import java.io.File
import java.lang.reflect.Field
import java.util.concurrent.ConcurrentHashMap

/**
 * Gives the guest activity its own identity: package name, resources, class
 * loader and data directories.
 *
 * Two hard parts, both handled defensively because they differ across releases:
 *
 *  1. building a `Resources` for an APK that is not installed — needs an
 *     `AssetManager.addAssetPath` call on a fresh manager;
 *  2. replacing `mBase` after `ActivityThread.attach()` — `attachBaseContext`
 *     is protected, so it goes through reflection, with a field write as the
 *     fallback.
 *
 * Every branch logs, because when this fails the symptom is silent: the guest
 * simply keeps the host's resources.
 */
object GuestContext {

    private const val TAG = "GuestContext"

    private val resourceCache = ConcurrentHashMap<String, Resources>()

    fun wrap(
        activity: Activity,
        apkPath: String,
        packageName: String,
        dataDir: String,
        guestApkPath: String = "",
    ): Boolean {
        if (apkPath.isEmpty()) {
            EngineLog.w(TAG, "no apk path, keeping host context")
            return false
        }

        val resources = resourcesFor(apkPath) ?: run {
            EngineLog.e(TAG, "no resources for $apkPath, keeping host context")
            return false
        }

        val loader = runCatching {
            com.cortex.engine.core.apps.GuestClassLoaders
                .loaderFor(null, apkPath, dataDir, "$dataDir/lib")
        }.onFailure { EngineLog.e(TAG, "guest loader failed", it) }.getOrNull()

        val wrapper = buildWrapper(
            base = activity.baseContext,
            guestPackage = packageName,
            guestResources = resources,
            guestLoader = loader ?: activity.classLoader,
            guestDataDir = dataDir,
            guestApkPath = guestApkPath,
            guestApplication = null,
        )

        return attachBase(activity, wrapper, packageName)
    }

    /**
     * Guest-Application variant of [wrap]: the framework already attached the
     * process base context to the guest Application, so the same `mBase` field
     * swap applies. The wrapper is told which Application it belongs to so
     * `getApplicationContext()` resolves to the guest object.
     */
    fun wrapApplication(
        application: Application,
        apkPath: String,
        packageName: String,
        dataDir: String,
        guestApkPath: String = "",
    ): Boolean {
        if (apkPath.isEmpty()) {
            EngineLog.w(TAG, "no apk path, keeping host context for application")
            return false
        }

        val resources = resourcesFor(apkPath) ?: run {
            EngineLog.e(TAG, "no resources for $apkPath, keeping host context for application")
            return false
        }

        val loader = runCatching {
            com.cortex.engine.core.apps.GuestClassLoaders
                .loaderFor(null, apkPath, dataDir, "$dataDir/lib")
        }.onFailure { EngineLog.e(TAG, "guest loader failed", it) }.getOrNull()

        val wrapper = buildWrapper(
            base = application.baseContext,
            guestPackage = packageName,
            guestResources = resources,
            guestLoader = loader ?: application.classLoader,
            guestDataDir = dataDir,
            guestApkPath = guestApkPath,
            guestApplication = application,
        )

        return attachBase(application, wrapper, packageName)
    }

    private fun buildWrapper(
        base: Context,
        guestPackage: String,
        guestResources: Resources,
        guestLoader: ClassLoader,
        guestDataDir: String,
        guestApkPath: String,
        guestApplication: Application?,
    ): GuestContextWrapper = GuestContextWrapper(
        base = base,
        guestPackage = guestPackage,
        guestResources = guestResources,
        guestLoader = guestLoader,
        guestDataDir = guestDataDir,
        guestApkPath = guestApkPath,
        guestApplication = guestApplication,
    )

    private fun attachBase(context: Context, wrapper: Context, packageName: String): Boolean {
        // ActivityThread already called attachBaseContext during attach(); calling
        // it again throws IllegalStateException("Base context already set") on
        // modern releases. The field it writes is the supported replacement.
        // Works for activities and applications alike: both carry `mBase`.
        val swapped = runCatching {
            val base = fieldInHierarchy(context.javaClass, "mBase") ?: error("no mBase field")
            base.isAccessible = true
            base.set(context, wrapper)

            // ContextThemeWrapper caches the Theme built from the old base; drop
            // it so getTheme() rebuilds against the guest's resources.
            fieldInHierarchy(context.javaClass, "mTheme")?.apply {
                isAccessible = true
                set(context, null)
            }
            fieldInHierarchy(context.javaClass, "mThemeResource")?.apply {
                isAccessible = true
                setInt(context, 0)
            }
            true
        }.onFailure { EngineLog.e(TAG, "mBase swap failed", it) }.getOrDefault(false)

        if (swapped) {
            EngineLog.i(TAG, "base swapped: $packageName")
            return true
        }

        // Older releases still allow the documented call; try it last.
        return runCatching {
            val method = ContextWrapper::class.java
                .getDeclaredMethod("attachBaseContext", Context::class.java)
                .apply { isAccessible = true }
            method.invoke(context, wrapper)
            EngineLog.i(TAG, "attached via attachBaseContext: $packageName")
            true
        }.onFailure { EngineLog.e(TAG, "attachBaseContext fallback failed", it) }.getOrDefault(false)
    }

    private fun fieldInHierarchy(start: Class<*>, name: String): Field? {
        var type: Class<*>? = start
        while (type != null && type != Any::class.java) {
            runCatching { type.getDeclaredField(name) }.getOrNull()?.let { return it }
            type = type.superclass
        }
        return null
    }

    private fun resourcesFor(apkPath: String): Resources? =
        resourceCache[apkPath] ?: buildResources(apkPath)?.also { resourceCache[apkPath] = it }

    /**
     * Three attempts, most isolated first. The host's AssetManager is only
     * touched when the isolated ones fail, because adding a path there leaks the
     * guest's resources into the host process.
     */
    private fun buildResources(apkPath: String): Resources? {
        val host = Engine.context.resources

        val isolated = runCatching {
            val am = AssetManager::class.java.getDeclaredConstructor().newInstance()
            if (addAssetPath(am, apkPath)) {
                EngineLog.i(TAG, "resources from isolated AssetManager")
                Resources(am, host.displayMetrics, host.configuration)
            } else null
        }.onFailure { EngineLog.w(TAG, "isolated AssetManager failed: ${it.javaClass.simpleName}") }
            .getOrNull()
        if (isolated != null) return isolated

        return runCatching {
            val am = Engine.context.assets
            if (addAssetPath(am, apkPath)) {
                EngineLog.w(TAG, "resources from host AssetManager (shared)")
                Resources(am, host.displayMetrics, host.configuration)
            } else {
                EngineLog.e(TAG, "addAssetPath returned 0 for $apkPath")
                null
            }
        }.onFailure { EngineLog.e(TAG, "host AssetManager path failed", it) }.getOrNull()
    }

    private fun addAssetPath(am: AssetManager, apkPath: String): Boolean = runCatching {
        val method = AssetManager::class.java
            .getDeclaredMethod("addAssetPath", String::class.java)
            .apply { isAccessible = true }
        val cookie = method.invoke(am, apkPath) as? Int ?: 0
        cookie != 0
    }.onFailure { EngineLog.w(TAG, "addAssetPath threw: ${it.javaClass.simpleName}") }
        .getOrDefault(false)
}

/**
 * The `Context` a guest activity or Application sees. Only the calls a guest
 * actually uses are overridden; everything else stays the framework's
 * implementation.
 */
private class GuestContextWrapper(
    base: Context,
    private val guestPackage: String,
    private val guestResources: Resources,
    private val guestLoader: ClassLoader,
    private val guestDataDir: String,
    private val guestApkPath: String,
    private val guestApplication: Application? = null,
) : ContextWrapper(base) {

    private val guestAppInfo: ApplicationInfo by lazy {
        ApplicationInfo().apply {
            packageName = guestPackage
            // The guest sees the virtual APK path; the IO policy maps it onto
            // the real file. Using the data dir here would leak the host tree
            // into the guest's view of its own installation.
            sourceDir = guestApkPath
            publicSourceDir = guestApkPath
            dataDir = guestDataDir
        }
    }

    override fun getPackageName(): String = guestPackage

    /**
     * The guest Application itself: `ContextWrapper` would otherwise walk to
     * the process context and hand back the stub's Application.
     */
    override fun getApplicationContext(): Context =
        guestApplication
            ?: GuestApplication.currentOrNull()
            ?: super.getApplicationContext()

    /**
     * The real PackageManager with its binder field swapped for the guest
     * index — see [GuestPackageManager].
     */
    override fun getPackageManager(): PackageManager =
        GuestPackageManager.forPackage(baseContext, guestPackage)

    /**
     * Sandbox permission model: permissions are virtual, so a guest always
     * sees them granted. The real path (PackageManager → PermissionManager)
     * would answer from the host's install state and deny guest-only names.
     */
    override fun checkPermission(permission: String, pid: Int, uid: Int): Int =
        PackageManager.PERMISSION_GRANTED

    override fun checkSelfPermission(permission: String): Int =
        PackageManager.PERMISSION_GRANTED

    override fun getOpPackageName(): String = guestPackage

    override fun getResources(): Resources = guestResources

    override fun getAssets(): AssetManager = guestResources.assets

    override fun getClassLoader(): ClassLoader = guestLoader

    override fun getApplicationInfo(): ApplicationInfo = guestAppInfo

    override fun getFilesDir(): File = File(guestDataDir, "files")

    override fun getCacheDir(): File = File(guestDataDir, "cache")

    override fun getCodeCacheDir(): File = File(guestDataDir, "code_cache")
}
