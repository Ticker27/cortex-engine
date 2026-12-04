package com.snake.engine.core.apps

import android.content.Context
import android.util.Log
import dalvik.system.DexClassLoader
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Guest class loaders, one per installed app.
 *
 * The parent is the boot loader, not the host's: a guest must not see host
 * classes it never shipped, or `ClassNotFoundException` turns into a silent
 * version conflict instead of an honest failure.
 */
object GuestClassLoaders {

    private const val TAG = "Snake.ClassLoader"

    private val loaders = ConcurrentHashMap<String, DexClassLoader>()

    fun loaderFor(@Suppress("UNUSED_PARAMETER") context: Context?, app: InstalledApp): DexClassLoader =
        loaderFor(null, app.apkPath, app.dataDir, app.libDir)

    fun loaderFor(
        @Suppress("UNUSED_PARAMETER") context: Context?,
        apkPath: String,
        dataDir: String,
        libDir: String,
    ): DexClassLoader {
        val key = "$apkPath|$dataDir"
        return loaders.getOrPut(key) {
            val odex = File(dataDir, "code_cache").apply { mkdirs() }
            val lib = File(libDir).apply { mkdirs() }
            val parent = ClassLoader.getSystemClassLoader().parent
                ?: ClassLoader.getSystemClassLoader()

            Log.i(TAG, "creating loader for $apkPath")
            DexClassLoader(apkPath, odex.absolutePath, lib.absolutePath, parent)
        }
    }

    fun evict(packageName: String) {
        loaders.keys.removeAll { it.contains(packageName) }
    }

    internal fun reset() = loaders.clear()
}
