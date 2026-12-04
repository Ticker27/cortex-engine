package com.cortex.engine.core.apps

import android.content.Context
import android.util.Log
import dalvik.system.DexClassLoader
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Guest class loaders, one per installed app.
 *
 * Two platform rules shape this class:
 *
 *  - ART refuses a dex file that is writable (API 34+: "Writable dex file … is
 *    not allowed"), so the APK is frozen before the loader is created.
 *  - The parent is the boot loader, not the host's: a guest must not see host
 *    classes it never shipped, or a version conflict turns into a silent
 *    `ClassNotFoundException` two screens later.
 */
object GuestClassLoaders {

    private const val TAG = "Cortex.ClassLoader"

    private val loaders = ConcurrentHashMap<String, DexClassLoader>()

    fun loaderFor(context: Context?, app: InstalledApp): DexClassLoader =
        loaderFor(context, app.apkPath, app.dataDir, app.libDir)

    fun loaderFor(
        @Suppress("UNUSED_PARAMETER") context: Context?,
        apkPath: String,
        dataDir: String,
        libDir: String,
    ): DexClassLoader {
        val key = "$apkPath|$dataDir"
        return loaders.getOrPut(key) { create(apkPath, dataDir, libDir) }
    }

    private fun create(apkPath: String, dataDir: String, libDir: String): DexClassLoader {
        val apk = File(apkPath)
        check(apk.isFile && apk.canRead()) { "guest apk is missing or unreadable: $apkPath" }
        if (apk.canWrite()) {
            Log.i(TAG, "freezing $apkPath before loading")
            apk.setReadOnly()
        }

        val odex = File(dataDir, "code_cache").apply { mkdirs() }
        val lib = File(libDir).apply { mkdirs() }
        val parent = ClassLoader.getSystemClassLoader().parent ?: ClassLoader.getSystemClassLoader()

        Log.i(TAG, "loader: apk=$apkPath odex=$odex")
        return DexClassLoader(apkPath, odex.absolutePath, lib.absolutePath, parent)
    }

    fun evict(packageName: String) {
        loaders.keys.removeAll { it.contains(packageName) }
    }

    internal fun reset() = loaders.clear()
}
