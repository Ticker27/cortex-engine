package com.cortex.engine.core.apps

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import com.cortex.engine.core.EngineLog
import java.io.File

/**
 * The engine's index of installed guest apps.
 *
 * Every guest APK that has been installed (via [AppInstaller]) is recorded
 * here. The index is the single source of truth that [GuestPackageManager]
 * reads from when spoofing package queries.
 *
 * The index is loaded once at [Engine.install] and kept in memory. Writes go
 * to `packages.json` in the system tree; the file is the on-disk snapshot,
 * the in-memory list is the live view.
 */
object PackageRepository {

    private const val TAG = "Cortex.PackageRepo"

    @Volatile
    private var apps: List<InstalledApp> = emptyList()

    @Volatile
    private var loaded: Boolean = false

    /**
     * Load the index from disk. Called by [Engine.install] in every process.
     */
    @Synchronized
    fun load(context: Context) {
        if (loaded) return
        val file = com.cortex.engine.core.storage.RootLayout.packagesIndex()
        apps = InstalledApp.loadAll(file)
        loaded = true
        EngineLog.i(TAG, "loaded ${apps.size} installed apps")
    }

    /**
     * Persist the current index to disk. Called after every install/uninstall.
     */
    @Synchronized
    fun persist(): Boolean {
        val file = com.cortex.engine.core.storage.RootLayout.packagesIndex()
        return InstalledApp.saveAll(apps, file)
    }

    /**
     * Add or update an app in the index and persist immediately.
     */
    @Synchronized
    fun upsert(app: InstalledApp) {
        apps = apps.filterNot { it.packageName == app.packageName } + app
        persist()
        EngineLog.i(TAG, "index updated: ${app.packageName}")
    }

    /**
     * Remove an app from the index and persist immediately.
     */
    @Synchronized
    fun remove(packageName: String): Boolean {
        val removed = apps.any { it.packageName == packageName }
        apps = apps.filterNot { it.packageName == packageName }
        if (removed) persist()
        return removed
    }

    @Synchronized
    fun isInstalled(packageName: String): Boolean = apps.any { it.packageName == packageName }

    @Synchronized
    fun get(packageName: String): InstalledApp? = apps.firstOrNull { it.packageName == packageName }

    @Synchronized
    fun all(): List<InstalledApp> = apps.toList()

    @Synchronized
    fun getUid(packageName: String): Int? = get(packageName)?.uid

    /** Teardown: reset the in-memory index. */
    @Synchronized
    fun reset() {
        apps = emptyList()
        loaded = false
    }

    // ---- queries used by GuestPackageManager ------------------------------

    @Synchronized
    fun getPackageInfo(packageName: String): PackageInfo? {
        val app = get(packageName) ?: return null
        return PackageInfo().apply {
            packageName = app.packageName
            versionName = app.versionName
            versionCode = app.versionCode
            applicationInfo = getApplicationInfo(packageName)
        }
    }

    @Synchronized
    fun getApplicationInfo(packageName: String): ApplicationInfo? {
        val app = get(packageName) ?: return null
        return ApplicationInfo().apply {
            name = packageName
            packageName = app.packageName
            label = app.label
            sourceDir = app.apkPath
            dataDir = app.realDataDir().absolutePath
            nativeLibraryDir = app.nativeLibDir
            flags = ApplicationInfo.FLAG_SYSTEM_APP or ApplicationInfo.FLAG_INSTALLED
            minSdkVersion = app.minSdk
            targetSdkVersion = app.targetSdk
        }
    }

    @Synchronized
    fun getActivityInfo(packageName: String, className: String?): ActivityInfo? {
        val app = get(packageName) ?: return null
        return ActivityInfo().apply {
            this.packageName = app.packageName
            this.name = className ?: ""
            applicationInfo = getApplicationInfo(packageName)
        }
    }

    @Synchronized
    fun getInstalledPackages(): List<PackageInfo> = apps.map { app ->
        PackageInfo().apply {
            packageName = app.packageName
            versionName = app.versionName
            versionCode = app.versionCode
            applicationInfo = getApplicationInfo(app.packageName)
        }
    }

    @Synchronized
    fun getInstalledApplications(): List<ApplicationInfo> = apps.mapNotNull { getApplicationInfo(it.packageName) }

    @Synchronized
    fun queryIntentActivities(intent: Intent?): List<ResolveInfo> {
        if (intent == null) return emptyList()
        return apps.mapNotNull { app ->
            ResolveInfo().apply {
                resolveActivityInfo = ActivityInfo().apply {
                    packageName = app.packageName
                    name = intent.component?.className ?: ""
                    applicationInfo = getApplicationInfo(app.packageName)
                }
                resolvePackageName = app.packageName
            }
        }
    }

    @Synchronized
    fun resolveActivity(intent: Intent?): ResolveInfo? {
        if (intent == null) return null
        return queryIntentActivities(intent).firstOrNull()
    }

    @Synchronized
    fun getPackageArchiveInfo(apkPath: String): PackageInfo? {
        val app = apps.firstOrNull { it.apkPath == apkPath } ?: return null
        return getPackageInfo(app.packageName)
    }

    @Synchronized
    fun getApplicationLabel(packageName: String): CharSequence? =
        get(packageName)?.label ?: packageName
}
