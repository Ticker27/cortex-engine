package com.cortex.engine.core.apps

import com.cortex.engine.core.ClientConfig
import com.cortex.engine.core.EngineLog
import com.cortex.engine.core.storage.RootLayout
import dalvik.system.DexClassLoader

/**
 * Creates the guest class loader for a given slot.
 *
 * The guest class loader is a `DexClassLoader` whose parent is the boot class
 * loader (not the host app's class loader). This is essential: if the guest
 * class loader's parent were the host class loader, the guest would see the
 * host app's classes and could accidentally (or deliberately) access host
 * internals. The guest should only see its own dex + the Android framework.
 *
 * The class loader reads classes from the frozen APK at
 * `data/app/<pkg>/base.apk` and native libraries from
 * `data/app/<pkg>/lib/`.
 */
object GuestClassLoaders {

    private const val TAG = "Cortex.ClassLoaders"

    @Volatile
    private var currentLoader: DexClassLoader? = null

    @Volatile
    private var currentPackage: String? = null

    /**
     * Get or create the guest class loader for [config].
     *
     * If a loader for the same package already exists, it is returned
     * (the loader is cached per-package so multiple Activities in the same
     * slot share one loader).
     */
    fun loaderFor(config: ClientConfig): DexClassLoader {
        synchronized(this) {
            if (currentPackage == config.packageName && currentLoader != null) {
                return currentLoader!!
            }

            val apkPath = RootLayout.guestApk(config.packageName).absolutePath
            val libDir = RootLayout.guestLibDir(config.packageName).absolutePath

            // The parent is the boot class loader. We get it via
            // ClassLoader.getSystemClassLoader() which on Android returns the
            // boot class loader for the application process.
            val parent = ClassLoader.getSystemClassLoader()

            val loader = DexClassLoader(
                apkPath,
                RootLayout.dataDir().absolutePath,
                libDir,
                parent,
            )

            currentLoader = loader
            currentPackage = config.packageName

            EngineLog.i(TAG, "created DexClassLoader for ${config.packageName}")
            return loader
        }
    }

    /** Teardown: drop the cached loader. */
    internal fun reset() {
        synchronized(this) {
            currentLoader = null
            currentPackage = null
        }
    }
}
