package com.cortex.engine.core.apps

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import com.cortex.engine.core.EngineLog
import com.cortex.engine.core.storage.RootLayout
import com.cortex.engine.core.storage.UidConfig
import java.io.File
import java.util.zip.ZipFile

/**
 * Installs a guest APK into the engine's shell tree.
 *
 * Layout is the reference engine's: `root/data/app/<pkg>/base.apk` (immutable),
 * `root/data/user/0/<pkg>` (writable), `root/system/uid.conf` (identity). Nothing
 * is written under the host's own `files/` paths, so the guest's view and the
 * engine's view are two clearly separated trees.
 */
object AppInstaller {

    private const val TAG = "Cortex.Installer"
    private const val FLAGS = PackageManager.GET_ACTIVITIES or PackageManager.GET_META_DATA or
        PackageManager.GET_PROVIDERS or PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS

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

        RootLayout.prepare(context)
        val appDir = RootLayout.appDir(context, packageName).apply { mkdirs() }

        // The reference engine does not copy the APK into its own tree: its
        // `data/app/<pkg>/` holds only `package.conf` (plus an empty `lib/`) and
        // the guest is served from the real installed APK. Copying 174 MB per
        // import wastes space and desynchronises the guest from the platform.
        val realApk = resolveInstalledApk(context, packageName)
            ?: return Result.failure("package not installed: $packageName")
        val realLib = resolveInstalledLib(context, packageName)

        return try {
            // Keep the directory shape (empty lib/) for layout parity; no files.
            RootLayout.appLib(context, packageName).apply { mkdirs() }

            val uid = UidConfig.assign(context, packageName, 0)

            val userData = RootLayout.userData(context, packageName, 0)
            listOf(
                userData,
                RootLayout.userFiles(context, packageName, 0),
                RootLayout.userCache(context, packageName, 0),
                RootLayout.userDatabases(context, packageName, 0),
                RootLayout.userLib(context, packageName, 0),
                RootLayout.userDe(context, packageName, 0),
                RootLayout.externalData(context, packageName, 0),
            ).forEach { it.mkdirs() }

            val app = InstalledApp(
                packageName = packageName,
                label = info.applicationInfo?.let { applicationLabel(context, it, apk) } ?: packageName,
                versionCode = info.longVersionCode,
                versionName = info.versionName ?: "0",
                apkPath = realApk,
                dataDir = userData.absolutePath,
                libDir = realLib,
                activities = info.activities?.map { it.name } ?: emptyList(),
                providers = info.providers
                    ?.mapNotNull { p -> p.authority?.let { "$it|${p.name}" } }
                    ?: emptyList(),
                applicationClass = info.applicationInfo?.className.orEmpty(),
                userId = 0,
                appId = uid.appId,
            )

            PackageRepository.upsert(context, app)
            EngineLog.i(
                TAG,
                "installed ${app.packageName} uid=${app.uidLabel} " +
                    "apk=$realApk lib=$realLib data=${userData.absolutePath}",
            )
            Result(true, app)
        } catch (t: Throwable) {
            EngineLog.e(TAG, "install failed for $packageName", t)
            Result.failure("${t.javaClass.simpleName}: ${t.message}")
        }
    }

    /** Imports an app already installed on the device, the way the host adds GMS. */
    fun installInstalledPackage(context: Context, packageName: String): Result {
        val appInfo = try {
            context.packageManager.getApplicationInfo(packageName, 0)
        } catch (t: Throwable) {
            return Result.failure("$packageName is not installed on the device")
        }
        val source = appInfo.sourceDir ?: return Result.failure("$packageName has no source dir")
        return install(context, File(source))
    }

    private fun resolveInstalledApk(context: Context, packageName: String): String? = runCatching {
        context.packageManager.getApplicationInfo(packageName, 0).sourceDir
    }.getOrNull()

    private fun resolveInstalledLib(context: Context, packageName: String): String = runCatching {
        val info = context.packageManager.getApplicationInfo(packageName, 0)
        info.nativeLibraryDir ?: ""
    }.getOrDefault("")

    private fun readArchiveInfo(context: Context, apk: File): PackageInfo? = runCatching {
        context.packageManager.getPackageArchiveInfo(apk.absolutePath, FLAGS)
    }.getOrNull()

    private fun applicationLabel(
        context: Context,
        info: android.content.pm.ApplicationInfo,
        apk: File,
    ): String {
        info.sourceDir = apk.absolutePath
        info.publicSourceDir = apk.absolutePath
        return runCatching { context.packageManager.getApplicationLabel(info).toString() }
            .getOrDefault(info.packageName ?: "guest")
    }
}
