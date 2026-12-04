package com.cortex.engine.core.apps

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * One installed guest app.
 *
 * Persisted as flat JSON rather than SQLite: the record is small, the write is
 * atomic, and a corrupt file can be rebuilt from the APKs on disk.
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
    val installedAt: Long = System.currentTimeMillis(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("package", packageName)
        put("label", label)
        put("versionCode", versionCode)
        put("versionName", versionName)
        put("apk", apkPath)
        put("data", dataDir)
        put("lib", libDir)
        put("activities", JSONArray(activities))
        put("installedAt", installedAt)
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
            installedAt = json.optLong("installedAt"),
        )

        fun load(file: File): List<InstalledApp> {
            if (!file.exists()) return emptyList()
            return runCatching {
                val root = JSONObject(file.readText())
                val array = root.optJSONArray("apps") ?: return emptyList()
                (0 until array.length()).map { fromJson(array.getJSONObject(it)) }
            }.getOrElse { emptyList() }
        }

        fun save(file: File, apps: Collection<InstalledApp>) {
            val array = JSONArray()
            apps.forEach { array.put(it.toJson()) }
            val payload = JSONObject().put("apps", array).toString()

            // Write-then-rename: a kill mid-write must not truncate the index.
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.parentFile?.mkdirs()
            tmp.writeText(payload)
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        }
    }
}
