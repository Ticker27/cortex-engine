package com.cortex.engine.core.apps

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import com.cortex.engine.core.EngineLog
import java.io.File

/**
 * Installs a guest APK into engine storage.
 *
 * The copy happens before parsing is trusted: the index points at a file we own,
 * not at whatever path the caller handed us (which may be a content URI cache
 * the system deletes later).
 */
object AppInstaller {

    private const val TAG = "Cortex.Installer"
    private const val FLAGS = PackageManager.GET_ACTIVITIES or PackageManager.GET_META_DATA

    data class Result(val ok: Boolean, val app: InstalledApp?, val error: String? = null) {
        companion object {
            fun failure(reason: String) = Result(false, null, reason)
        }
    }

    fun install(context: Context, apk: File): Result {
        if (!apk.exists() || apk.length() == 0L) {
            return Result.failure("apk not found: ${apk.absolutePath}")
        }

        val info = readArchiveInfo(context, apk)
            ?: return Result.failure("cannot parse package info")
        val packageName = info.packageName ?: return Result.failure("package name missing")

        val dirs = StorageRepository.prepare(context, packageName)
        val target = StorageRepository.apkFile(context, packageName)
        target.parentFile?.mkdirs()

        return try {
            // Stage next to the target, freeze it, then rename into place.
            // Writing straight to the target fails on re-install because the
            // previous copy is read-only on purpose (ART rejects a writable dex).
            val staged = File(target.parentFile, target.name + ".tmp")
            staged.delete()
            apk.inputStream().use { input ->
                staged.outputStream().use { output -> input.copyTo(output, DEFAULT_BUFFER_SIZE) }
            }
            if (!staged.setReadOnly()) {
                EngineLog.w(TAG, "could not freeze ${staged.absolutePath}")
            }
            val bytes = staged.length()
            if (!staged.renameTo(target)) {
                target.delete()
                val bytes = staged.length()
            if (!staged.renameTo(target)) {
                    return Result.failure("cannot replace ${target.absolutePath}")
                }
            }
            EngineLog.i(TAG, "staged $bytes bytes -> ${target.absolutePath}")

            val app = InstalledApp(
                packageName = packageName,
                label = info.applicationInfo?.let { applicationLabel(context, it, apk) } ?: packageName,
                versionCode = info.longVersionCode,
                versionName = info.versionName ?: "0",
                apkPath = target.absolutePath,
                dataDir = dirs.data.absolutePath,
                libDir = dirs.lib.absolutePath,
                activities = info.activities?.map { it.name } ?: emptyList(),
            )

            PackageRepository.upsert(context, app)
            EngineLog.i(TAG, "installed ${app.packageName}: ${app.activities.size} activities")
            Result(true, app)
        } catch (t: Throwable) {
            EngineLog.e(TAG, "install failed for $packageName", t)
            Result.failure("${t.javaClass.simpleName}: ${t.message}")
        }
    }

    /**
     * Imports an app that is already installed on the device, the same way the
     * reference engine pulls GMS in: read its source dir, copy it into engine
     * storage, run it from there. Nothing is shipped inside our APK.
     */
    fun installInstalledPackage(context: Context, packageName: String): Result {
        val appInfo = try {
            context.packageManager.getApplicationInfo(packageName, 0)
        } catch (t: Throwable) {
            return Result.failure("$packageName is not installed on the device")
        }
        val source = appInfo.sourceDir ?: return Result.failure("$packageName has no source dir")
        return install(context, File(source))
    }

    private fun readArchiveInfo(context: Context, apk: File): PackageInfo? =
        context.packageManager.getPackageArchiveInfo(apk.absolutePath, FLAGS)

    private fun applicationLabel(
        context: Context,
        info: android.content.pm.ApplicationInfo,
        apk: File,
    ): String {
        // The label lives in the APK's resources; point the pm at the archive
        // before asking for it, otherwise every app is labelled by package name.
        info.sourceDir = apk.absolutePath
        info.publicSourceDir = apk.absolutePath
        return runCatching { context.packageManager.getApplicationLabel(info).toString() }
            .getOrDefault(info.packageName ?: "guest")
    }

}
