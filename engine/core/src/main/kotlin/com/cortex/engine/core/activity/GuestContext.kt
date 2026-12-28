package com.cortex.engine.core.activity

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Resources
import com.cortex.engine.core.ClientConfig
import com.cortex.engine.core.Engine
import com.cortex.engine.core.EngineLog

/**
 * Wraps the host [Context] so that a guest process sees itself as running as
 * its own package.
 *
 * Every guest Activity is handed a [GuestContextWrapper] instead of the raw
 * host context. The wrapper overrides the methods the guest (and the system
 * services it calls through the spoofed binders) inspect to determine the
 * running package:
 *
 *  - [getPackageName] → the guest package name
 *  - [getPackageManager] → a [GuestPackageManager] proxy that answers from the
 *    engine index
 *  - [getApplicationContext] / [getApplicationInfo] → the guest Application
 *  - [buildResources] / [createAssetManager] → an isolated AssetManager that
 *    reads from the guest APK, not the host APK
 *
 * The wrapper does not override file access — that is handled by the native
 * syscall hooks, which translate guest paths to real paths before the syscall
 * is issued.
 */
class GuestContextWrapper(
    base: Context,
    private val config: ClientConfig,
) : ContextWrapper(base) {

    private val tag = "Cortex.GuestContext"

    @Volatile
    private var guestAssetManager: AssetManager? = null

    @Volatile
    private var guestResources: Resources? = null

    override fun getPackageName(): String = config.packageName

    override fun getPackageManager(): android.content.pm.PackageManager =
        GuestPackageManager(super.getPackageManager(), config)

    override fun getApplicationContext(): Context {
        // Return the guest Application, not the host Application. The guest
        // Application is created by GuestApplication and stored on Engine.
        return Engine.guestApplication ?: super.getApplicationContext()
    }

    override fun getApplicationInfo(): android.content.pm.ApplicationInfo {
        // Synthesize an ApplicationInfo from the engine index so the guest sees
        // itself as installed at its own package name.
        return com.cortex.engine.core.apps.PackageRepository.getApplicationInfo(config.packageName)
            ?: super.getApplicationInfo()
    }

    override fun buildResources(): Resources {
        val existing = guestResources
        if (existing != null) return existing

        // Create an isolated AssetManager backed by the guest APK. The host
        // AssetManager reads from the host APK; the guest must read from its
        // own APK, otherwise resource IDs resolve to the wrong values.
        val assetManager = createGuestAssetManager()
        val resources = Resources(
            assetManager,
            super.resources.displayMetrics,
            super.resources.configuration,
        )
        guestAssetManager = assetManager
        guestResources = resources
        return resources
    }

    private fun createGuestAssetManager(): AssetManager {
        val apkPath = com.cortex.engine.core.storage.RootLayout.guestApk(config.packageName).absolutePath
        val assetManager = AssetManager::class.java.newInstance()
        // Add the guest APK to the AssetManager's search path.
        val addAssetPath = AssetManager::class.java.getDeclaredMethod("addAssetPath", String::class.java)
        addAssetPath.isAccessible = true
        addAssetPath.invoke(assetManager, apkPath)
        EngineLog.d(tag, "guest AssetManager created for ${config.packageName}")
        return assetManager
    }

    /**
     * Apply the guest theme overrides. The guest should not see the host's
     * theme; this swaps in a neutral theme so the guest Activity renders
     * correctly.
     */
    fun applyGuestTheme() {
        // The theme is set on the Activity's Context before onCreate; the
        // actual override happens in EngineInstrumentation.newActivity, where
        // the theme resource can be resolved from the guest APK.
    }
}
