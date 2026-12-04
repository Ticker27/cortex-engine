package com.cortex.engine.core.apps

import android.content.Context
import com.cortex.engine.core.EngineLog
import com.cortex.engine.core.storage.RootLayout
import com.cortex.engine.core.storage.UidConfig
import com.cortex.engine.core.storage.UserConfig
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Installed-app index (`root/system/packages.json`).
 *
 * The per-app `package.conf` under `root/data/app/<pkg>/` is the human-readable
 * mirror; this file is the one the engine reads at startup. Mutations are
 * serialized and the write is a rename, so a kill mid-install leaves the previous
 * index intact.
 */
object PackageRepository {

    private const val TAG = "Cortex.Packages"
    private const val FILE_NAME = "packages.json"

    private val lock = Any()
    private val apps = CopyOnWriteArrayList<InstalledApp>()

    @Volatile
    private var loaded = false

    private fun indexFile(context: Context): File =
        File(RootLayout.system(context), FILE_NAME)

    fun load(context: Context) {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            RootLayout.prepare(context)
            UserConfig.load(context)
            UidConfig.load(context)
            apps.clear()
            apps.addAll(InstalledApp.load(indexFile(context)))
            loaded = true
            EngineLog.i(TAG, "loaded ${apps.size} app(s), users=${UserConfig.all().size}")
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
        EngineLog.i(TAG, "installed ${app.packageName} v${app.versionCode} (${app.activities.size} activities)")
    }

    fun remove(context: Context, packageName: String): Boolean {
        val removed = synchronized(lock) {
            val hit = apps.removeAll { it.packageName == packageName }
            if (hit) persist(context)
            hit
        }
        if (removed) {
            RootLayout.appDir(context, packageName).deleteRecursively()
            RootLayout.userData(context, packageName, 0).deleteRecursively()
            UidConfig.release(context, packageName)
            EngineLog.i(TAG, "removed $packageName")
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
