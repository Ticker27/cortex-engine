package com.cortex.engine.core.apps

import com.cortex.engine.core.EngineLog
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * One guest app installed in the engine index.
 *
 * Stored as a JSON record in `packages.json` under the system tree. The
 * record captures everything the engine needs to launch the app: the APK
 * location, the guest-visible package name, the UID, and the native library
 * directory.
 *
 * The guest never sees this record directly — it sees the spoofed responses
 * from [com.cortex.engine.core.activity.GuestPackageManager], which are
 * generated from this record.
 */
data class InstalledApp(
    val packageName: String,
    val versionName: String,
    val versionCode: Int,
    val uid: Int,
    val apkPath: String,
    val nativeLibDir: String,
    val label: String,
    val minSdk: Int = 0,
    val targetSdk: Int = 0,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("packageName", packageName)
        .put("versionName", versionName)
        .put("versionCode", versionCode)
        .put("uid", uid)
        .put("apkPath", apkPath)
        .put("nativeLibDir", nativeLibDir)
        .put("label", label)
        .put("minSdk", minSdk)
        .put("targetSdk", targetSdk)

    companion object {
        private const val TAG = "Cortex.InstalledApp"

        fun fromJson(obj: JSONObject): InstalledApp = InstalledApp(
            packageName = obj.optString("packageName", ""),
            versionName = obj.optString("versionName", ""),
            versionCode = obj.optInt("versionCode", 0),
            uid = obj.optInt("uid", 0),
            apkPath = obj.optString("apkPath", ""),
            nativeLibDir = obj.optString("nativeLibDir", ""),
            label = obj.optString("label", ""),
            minSdk = obj.optInt("minSdk", 0),
            targetSdk = obj.optInt("targetSdk", 0),
        )

        /**
         * Serialize a list to the packages.json format.
         */
        fun saveAll(apps: List<InstalledApp>, file: File): Boolean {
            return runCatching {
                val arr = JSONArray()
                apps.forEach { arr.put(it.toJson()) }
                file.writeText(arr.toString(2))
                true
            }.onFailure {
                EngineLog.e(TAG, "failed to save packages index", it)
                false
            }.getOrDefault(false)
        }

        /**
         * Read all installed apps from the packages.json file.
         */
        fun loadAll(file: File): List<InstalledApp> {
            if (!file.exists()) return emptyList()
            return runCatching {
                val arr = JSONArray(file.readText())
                (0 until arr.length()).map { arr.getJSONObject(it) }.map { fromJson(it) }
            }.onFailure {
                EngineLog.w(TAG, "failed to load packages index", it)
                emptyList()
            }.getOrDefault(emptyList())
        }
    }

    /** Guest-visible data dir (the path name, not the real path). */
    fun guestDataDirPath(): String =
        com.cortex.engine.core.storage.RootLayout.guestDataPath(packageName)

    /** Real on-disk data dir for this app. */
    fun realDataDir(): File =
        com.cortex.engine.core.storage.RootLayout.guestDataDir(uid, packageName)

    /** Real on-disk APK path. */
    fun realApkPath(): File =
        com.cortex.engine.core.storage.RootLayout.guestApk(packageName)
}
