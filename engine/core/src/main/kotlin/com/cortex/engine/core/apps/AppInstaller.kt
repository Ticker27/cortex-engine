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

        RootLayout.prepare(context)
        val appDir = RootLayout.appDir(context, packageName).apply { mkdirs() }
        val target = RootLayout.apk(context, packageName)

        return try {
            stageApk(apk, target)

            val libs = extractNativeLibs(apk, RootLayout.appLib(context, packageName))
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
                apkPath = target.absolutePath,
                dataDir = userData.absolutePath,
                libDir = RootLayout.appLib(context, packageName).absolutePath,
                activities = info.activities?.map { it.name } ?: emptyList(),
                userId = 0,
                appId = uid.appId,
                applicationClass = info.applicationInfo?.name
                    ?: "android.app.Application",
            )

            writePackageConf(context, app)
            PackageRepository.upsert(context, app)
            EngineLog.i(
                TAG,
                "installed ${app.packageName} uid=${app.uidLabel} libs=$libs " +
                    "apk=${target.length()}B data=${userData.absolutePath}",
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

    /**
     * Copy next to the target, freeze it, rename into place.
     *
     * ART rejects a writable dex on API 34+, and a plain overwrite fails once the
     * previous copy is read-only — both are handled here.
     */
    private fun stageApk(source: File, target: File) {
        target.parentFile?.mkdirs()
        val staged = File(target.parentFile, target.name + ".tmp")
        staged.delete()
        source.inputStream().use { input ->
            staged.outputStream().use { output -> input.copyTo(output, DEFAULT_BUFFER_SIZE) }
        }
        val bytes = staged.length()
        if (!staged.setReadOnly()) EngineLog.w(TAG, "cannot freeze ${staged.absolutePath}")
        if (!staged.renameTo(target)) {
            target.delete()
            if (!staged.renameTo(target)) error("cannot replace ${target.absolutePath}")
        }
        EngineLog.i(TAG, "staged $bytes bytes -> ${target.absolutePath}")
    }

    /** Extracts `lib/<abi>/name.so` so the guest loader gets a real native lib dir. */
    private fun extractNativeLibs(apk: File, libRoot: File): Int {
        libRoot.mkdirs()
        var count = 0
        runCatching {
            ZipFile(apk).use { zip ->
                zip.entries().asSequence()
                    .filter { it.name.startsWith("lib/") && it.name.endsWith(".so") }
                    .forEach { entry ->
                        val parts = entry.name.split('/')
                        if (parts.size < 3) return@forEach
                        val abi = parts[1]
                        if (abi != "arm64-v8a") return@forEach
                        val out = File(File(libRoot, abi), parts.last())
                        out.parentFile?.mkdirs()
                        zip.getInputStream(entry).use { input ->
                            out.outputStream().use { output -> input.copyTo(output, DEFAULT_BUFFER_SIZE) }
                        }
                        out.setReadOnly()
                        count++
                    }
            }
        }.onFailure { EngineLog.w(TAG, "native lib extraction failed", it) }
        return count
    }

    private fun writePackageConf(context: Context, app: InstalledApp) {
        RootLayout.packageConf(context, app.packageName).writeText(
            buildString {
                appendLine("package=${app.packageName}")
                appendLine("label=${app.label}")
                appendLine("versionCode=${app.versionCode}")
                appendLine("versionName=${app.versionName}")
                appendLine("appId=${app.appId}")
                appendLine("userId=${app.userId}")
                appendLine("apk=${app.guestApkPath}")
                appendLine("data=${app.guestDataDir}")
                appendLine("application=${app.applicationClass}")
                app.activities.forEach { appendLine("activity=$it") }
            }
        )
    }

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
