package com.cortex.engine.core.apps

import com.cortex.engine.core.storage.PrototypeConf
import com.cortex.engine.core.storage.RootLayout
import java.io.File

/**
 * `root/data/app/<pkg>/package.conf` — the per-package record.
 *
 * The reference engine stores a serialized `PackageInfo` here using
 * length-prefixed UTF-16LE strings, and it is the **only** per-package state:
 * there is no `packages.json` index. Cortex keeps the same framing and the same
 * role (this file is authoritative), with a smaller, explicit field list:
 *
 *     "cortex.engine.package/1"
 *     package, label, versionName, versionCode, appId, userId,
 *     apk, data, lib
 *     activities.count, activities...
 *
 * The first four bytes of the file are the first string's character count,
 * which is what the on-device dump of the reference showed.
 */
object PackageConf {

    private const val FORMAT = "cortex.engine.package/1"

    fun write(context: android.content.Context, app: InstalledApp) {
        val target = RootLayout.packageConf(context, app.packageName)
        val fields = ArrayList<String>(16)
        fields += FORMAT
        fields += app.packageName
        fields += app.label
        fields += app.versionName
        fields += app.versionCode.toString()
        fields += app.appId.toString()
        fields += app.userId.toString()
        fields += app.apkPath
        fields += app.dataDir
        fields += app.libDir
        fields += app.activities.size.toString()
        fields += app.activities
        PrototypeConf.writeStrings(target, fields)
    }

    fun read(context: android.content.Context, packageName: String): InstalledApp? {
        val file = RootLayout.packageConf(context, packageName)
        val values = PrototypeConf.readStrings(file)
        if (values.size < 11 || values[0] != FORMAT) return null
        val activityCount = values[10].toIntOrNull() ?: 0
        val activities = values.drop(11).take(activityCount)
        return InstalledApp(
            packageName = values[1],
            label = values[2],
            versionName = values[3],
            versionCode = values[4].toLongOrNull() ?: 0L,
            appId = values[5].toIntOrNull() ?: 0,
            userId = values[6].toIntOrNull() ?: 0,
            apkPath = values[7],
            dataDir = values[8],
            libDir = values[9],
            activities = activities,
        )
    }

    /** Drops the record; the caller removes the directory tree itself. */
    fun delete(context: android.content.Context, packageName: String): Boolean =
        RootLayout.packageConf(context, packageName).delete()

    /** Every package that has a `package.conf`, i.e. the installed set. */
    fun scanAll(context: android.content.Context): List<InstalledApp> {
        val root = File(RootLayout.data(context), "app")
        val dirs = root.listFiles { file -> file.isDirectory } ?: return emptyList()
        return dirs.mapNotNull { dir -> read(context, dir.name) }
            .sortedBy { it.packageName }
    }
}
