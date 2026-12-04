package com.cortex.engine.core.apps

import android.content.Context
import android.util.Log
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Installed-app index.
 *
 * One lock around mutations, reads served from an immutable snapshot so a
 * launcher never observes a half-written list.
 */
object PackageRepository {

    private const val TAG = "Cortex.Packages"
    private const val FILE_NAME = "packages.json"

    private val lock = Any()
    private val apps = CopyOnWriteArrayList<InstalledApp>()

    @Volatile
    private var loaded = false

    private fun indexFile(context: Context): File =
        File(File(context.filesDir, "virtual"), FILE_NAME)

    fun load(context: Context) {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            apps.clear()
            apps.addAll(InstalledApp.load(indexFile(context)))
            loaded = true
            Log.i(TAG, "loaded ${apps.size} app(s)")
        }
    }

    fun all(): List<InstalledApp> = apps.toList()

    fun find(packageName: String): InstalledApp? = apps.firstOrNull { it.packageName == packageName }

    fun isInstalled(packageName: String): Boolean = find(packageName) != null

    fun upsert(context: Context, app: InstalledApp) {
        synchronized(lock) {
            apps.removeAll { it.packageName == app.packageName }
            apps.add(app)
            persist(context)
        }
        Log.i(TAG, "installed ${app.packageName} v${app.versionCode} (${app.activities.size} activities)")
    }

    fun remove(context: Context, packageName: String): Boolean {
        val removed = synchronized(lock) {
            val hit = apps.removeAll { it.packageName == packageName }
            if (hit) persist(context)
            hit
        }
        if (removed) {
            StorageRepository.appDir(context, packageName).deleteRecursively()
            StorageRepository.dataDir(context, packageName).deleteRecursively()
        }
        return removed
    }

    private fun persist(context: Context) {
        InstalledApp.save(indexFile(context), apps.toList())
    }

    internal fun reset() {
        apps.clear()
        loaded = false
    }
}
