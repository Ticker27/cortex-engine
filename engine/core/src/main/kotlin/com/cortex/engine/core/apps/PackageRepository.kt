package com.cortex.engine.core.apps

import android.content.Context
import com.cortex.engine.core.EngineLog
import com.cortex.engine.core.storage.RootLayout
import com.cortex.engine.core.storage.SystemConf
import com.cortex.engine.core.storage.UidConfig
import com.cortex.engine.core.storage.UserConfig
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Installed-app registry.
 *
 * The reference engine has **no** `packages.json`: each package carries its own
 * serialized record at `root/data/app/<pkg>/package.conf`, and the installed set
 * is whatever exists on disk. Cortex follows that model — [PackageConf] is the
 * single source of truth, so a half-written index cannot disagree with the tree.
 */
object PackageRepository {

    private const val TAG = "Cortex.Packages"

    private val lock = Any()
    private val apps = CopyOnWriteArrayList<InstalledApp>()

    @Volatile
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            RootLayout.prepare(context)
            SystemConf.ensure(context)
            UserConfig.load(context)
            UidConfig.load(context)
            apps.clear()
            apps.addAll(PackageConf.scanAll(context))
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
            PackageConf.write(context, app)
        }
        EngineLog.i(TAG, "installed ${app.packageName} v${app.versionCode} (${app.activities.size} activities)")
    }

    fun remove(context: Context, packageName: String): Boolean {
        val removed = synchronized(lock) {
            apps.removeAll { it.packageName == packageName }
            PackageConf.delete(context, packageName)
        }
        if (removed) {
            RootLayout.appDir(context, packageName).deleteRecursively()
            RootLayout.userData(context, packageName, 0).deleteRecursively()
            UidConfig.release(context, packageName)
            EngineLog.i(TAG, "removed $packageName")
        }
        return removed
    }

    internal fun reset() {
        apps.clear()
        loaded = false
    }
}
