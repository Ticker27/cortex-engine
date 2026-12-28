package com.cortex.engine.core.apps

import com.cortex.engine.core.storage.RootLayout
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * One installed guest app.
 *
 * Real paths point into the engine's `root/` tree; guest paths are what the app
 * itself sees (`/data/app/<pkg>/base.apk`, `/data/user/0/<pkg>`). Keeping both in
 * one record stops the two views from drifting apart.
 */
data class InstalledApp(
    val packageName: String,
    val label: String,
    val versionCode: Long,
    val versionName: String,
    val apkPath: String,
    val dataDir: String,
    val libDir: String,
    val activities: List<String>,
    val userId: Int = 0,
    val appId: Int = 0,
    val installedAt: Long = System.currentTimeMillis(),
    /**
     * Application class declared by the guest manifest (`android:name` on
     * `<application>`). Guest manifests without one — like the sample — get the
     * platform default. B5b's guest Application synthesis reads this.
     */
    val applicationClass: String = "android.app.Application",
) {
    val guestApkPath: String get() = RootLayout.guestApk(packageName)
    val guestDataDir: String get() = RootLayout.guestData(packageName, userId)
    val uidLabel: String get() = "u${userId}_a$appId"

    fun toJson(): JSONObject = JSONObject().apply {
        put("package", packageName)
        put("label", label)
        put("versionCode", versionCode)
        put("versionName", versionName)
        put("apk", apkPath)
        put("data", dataDir)
        put("lib", libDir)
        put("activities", JSONArray(activities))
        put("userId", userId)
        put("appId", appId)
        put("installedAt", installedAt)
        put("applicationClass", applicationClass)
    }

    /** Default launch target: the app's first declared activity. */
    val launchActivity: String?
        get() = activities.firstOrNull()

    companion object {
        fun fromJson(json: JSONObject): InstalledApp = InstalledApp(
            packageName = json.optString("package"),
            label = json.optString("label"),
            versionCode = json.optLong("versionCode"),
            versionName = json.optString("versionName"),
            apkPath = json.optString("apk"),
            dataDir = json.optString("data"),
            libDir = json.optString("lib"),
            activities = json.optJSONArray("activities")?.let { array ->
                (0 until array.length()).map(array::getString)
            } ?: emptyList(),
            userId = json.optInt("userId", 0),
            appId = json.optInt("appId", 0),
            installedAt = json.optLong("installedAt"),
            applicationClass = json.optString("applicationClass", "android.app.Application"),
        )

        fun load(file: File): List<InstalledApp> {
            if (!file.exists()) return emptyList()
            return runCatching {
                val root = JSONObject(file.readText())
                val array = root.optJSONArray("apps") ?: return emptyList()
                (0 until array.length()).map { fromJson(array.getJSONObject(it)) }
            }.getOrDefault(emptyList())
        }

        fun save(file: File, apps: List<InstalledApp>) {
            file.parentFile?.mkdirs()
            val json = JSONObject().put("apps", JSONArray().apply {
                apps.forEach { put(it.toJson()) }
            })
            val staged = File(file.parentFile, file.name + ".tmp")
            staged.writeText(json.toString())
            if (!staged.renameTo(file)) {
                file.delete()
                staged.renameTo(file)
            }
        }
    }
}
