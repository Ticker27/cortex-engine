package com.cortex.engine.core.activity

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ApplicationInfo
import android.content.res.AssetManager
import android.content.res.Resources
import android.view.ContextThemeWrapper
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
        libDir: String = "",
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
                .loaderFor(null, apkPath, dataDir, libDir.ifEmpty { "$dataDir/lib" })
        }.onFailure { EngineLog.e(TAG, "guest loader failed", it) }.getOrNull()

        val wrapper = GuestContextWrapper(
            base = activity.baseContext,
            guestPackage = packageName,
            guestResources = resources,
            guestLoader = loader ?: activity.classLoader,
            guestDataDir = dataDir,
            guestApkPath = apkPath,
            guestLibDir = libDir.ifEmpty { "$dataDir/lib" },
        )

        return attachBase(activity, wrapper, packageName)
    }

    private fun attachBase(activity: Activity, wrapper: Context, packageName: String): Boolean {
        // ActivityThread already called attachBaseContext during attach(); calling
        // it again throws IllegalStateException("Base context already set") on
        // modern releases. The field it writes is the supported replacement.
        val swapped = runCatching {
            val base = fieldInHierarchy(activity.javaClass, "mBase") ?: error("no mBase field")
            base.isAccessible = true
            base.set(activity, wrapper)

            // ContextThemeWrapper caches the Theme built from the old base; drop
            // it so getTheme() rebuilds against the guest's resources.
            fieldInHierarchy(activity.javaClass, "mTheme")?.apply {
                isAccessible = true
                set(activity, null)
            }
            fieldInHierarchy(activity.javaClass, "mThemeResource")?.apply {
                isAccessible = true
                setInt(activity, 0)
            }
            // ContextThemeWrapper caches the Resources built from the old base.
            // Leaving mResources set makes getResources() keep returning the
            // host table even after mBase is swapped (ResourcesNotFound at the
            // first guest layout inflate).
            fieldInHierarchy(activity.javaClass, "mResources")?.apply {
                isAccessible = true
                set(activity, null)
            }
            true
        }.onFailure { EngineLog.e(TAG, "mBase swap failed", it) }.getOrDefault(false)

        if (swapped) {
            EngineLog.i(TAG, "base swapped: $packageName")
            return true
        }

        // Older releases still allow the documented call; try it last.
        return runCatching {
            val method = ContextThemeWrapper::class.java
                .getDeclaredMethod("attachBaseContext", Context::class.java)
                .apply { isAccessible = true }
            method.invoke(activity, wrapper)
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

    /** A Context for the guest Application (not an Activity). */
    fun contextForApplication(
        apkPath: String,
        packageName: String,
        dataDir: String,
        libDir: String,
    ): Context {
        val resources = resourcesFor(apkPath) ?: Engine.context.resources
        val loader = runCatching {
            com.cortex.engine.core.apps.GuestClassLoaders
                .loaderFor(null, apkPath, dataDir, libDir.ifEmpty { "$dataDir/lib" })
        }.getOrDefault(Engine.context.classLoader)
        return GuestContextWrapper(
            base = Engine.context,
            guestPackage = packageName,
            guestResources = resources,
            guestLoader = loader,
            guestDataDir = dataDir,
            guestApkPath = apkPath,
            guestLibDir = libDir.ifEmpty { "$dataDir/lib" },
        )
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
 * The `Context` a guest activity sees. Only the calls a guest actually uses are
 * overridden; everything else stays the framework's implementation.
 */
internal class GuestContextWrapper(
    base: Context,
    private val guestPackage: String,
    private val guestResources: Resources,
    private val guestLoader: ClassLoader,
    private val guestDataDir: String,
    private val guestApkPath: String,
    private val guestLibDir: String,
) : ContextWrapper(base) {

    private val guestAppInfo: ApplicationInfo by lazy {
        ApplicationInfo().apply {
            packageName = guestPackage
            sourceDir = guestApkPath
            publicSourceDir = guestApkPath
            dataDir = guestDataDir
            nativeLibraryDir = guestLibDir
        }
    }

    override fun getPackageName(): String = guestPackage

    override fun getOpPackageName(): String = guestPackage

    override fun getResources(): Resources = guestResources

    override fun getAssets(): AssetManager = guestResources.assets

    override fun getClassLoader(): ClassLoader = guestLoader

    override fun getApplicationInfo(): ApplicationInfo = guestAppInfo

    override fun getFilesDir(): File = File(guestDataDir, "files")

    override fun getCacheDir(): File = File(guestDataDir, "cache")

    override fun getCodeCacheDir(): File = File(guestDataDir, "code_cache")
}
