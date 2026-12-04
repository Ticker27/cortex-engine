package com.cortex.engine.core.apps

import android.content.Context
import java.io.File

/**
 * Per-app storage layout.
 *
 * Everything a guest writes lives under `files/virtual`, so uninstalling is one
 * recursive delete and a slot never sees another slot's files.
 */
object StorageRepository {

    private fun virtualRoot(context: Context): File = File(context.filesDir, "virtual")

    fun appDir(context: Context, packageName: String): File =
        File(File(virtualRoot(context), "apps"), packageName)

    fun dataDir(context: Context, packageName: String): File =
        File(File(virtualRoot(context), "data"), packageName)

    fun apkFile(context: Context, packageName: String): File =
        File(appDir(context, packageName), "base.apk")

    fun libDir(context: Context, packageName: String): File =
        File(appDir(context, packageName), "lib")

    /**
     * Creates the tree a guest process expects and returns it.
     *
     * `app/` holds only immutable files (the APK and, later, extracted libs);
     * `data/` is the writable half. Keeping that split is what lets the loader
     * hand ART a read-only path.
     */
    fun prepare(context: Context, packageName: String): Directories {
        val app = appDir(context, packageName).apply { mkdirs() }
        val data = dataDir(context, packageName)
        val files = File(data, "files").apply { mkdirs() }
        val cache = File(data, "cache").apply { mkdirs() }
        val odex = File(data, "code_cache").apply { mkdirs() }
        val lib = File(app, "lib").apply { mkdirs() }
        return Directories(app, data, files, cache, odex, lib)
    }

    data class Directories(
        val app: File,
        val data: File,
        val files: File,
        val cache: File,
        val odex: File,
        val lib: File,
    )
}
