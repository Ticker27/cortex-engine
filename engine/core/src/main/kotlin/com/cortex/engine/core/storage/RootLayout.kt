package com.cortex.engine.core.storage

import android.content.Context
import com.cortex.engine.core.EngineLog
import java.io.File

/**
 * The on-disk layout for every piece of state the engine owns.
 *
 * All paths live under `<app cache>/root/` so a single "delete the root tree"
 * operation resets the entire sandbox without touching the host app's own
 * private data.
 *
 * The guest-visible path names are the keys the IO policy maps to these real
 * paths; the guest process never sees the real locations directly — it only
 * ever sees the guest path names, which the native hooks translate.
 *
 * Layout:
 *
 * ```
 * <app cache>/root/
 *   system/
 *     accounts/          — fake account records
 *     uid/               — uid map (guest uid -> host uid)
 *     user/              — per-user config
 *     shared-user/       — shared uid config
 *     fake-location.conf — spoofed location
 *     packages.json      — the app index
 *   data/
 *     app/<pkg>/
 *       base.apk         — frozen guest APK
 *       lib/             — extracted guest native libs
 *       package.conf     — guest package metadata
 *     user/<uid>/<pkg>/
 *       files/           — guest files
 *       cache/
 *       databases/
 *       lib/
 *     user_de/
 *   externalRoot/
 *     storage/emulated/<uid>/Android/data/<pkg>
 * ```
 */
object RootLayout {

    private const val TAG = "Cortex.RootLayout"
    const val ROOT_DIR = "root"

    private val root: File get() = cacheRoot()

    private fun cacheRoot(): File =
        // `cacheDir` is stable across reboots on the host app's own cache
        // partition and is wiped only when the user clears the app cache —
        // which is exactly when the sandbox should be reset.
        // The engine context is set by Engine.install().
        com.cortex.engine.core.Engine.context.cacheDir.apply {
            // Ensure the root tree exists.
            if (!exists()) mkdirs()
        }

    fun migrate(context: Context) {
        val app = context.applicationContext
        val dir = File(app.cacheDir, ROOT_DIR)
        if (!dir.exists()) {
            dir.mkdirs()
            EngineLog.i(TAG, "migrate: created fresh root tree at ${dir.absolutePath}")
            return
        }
        // Legacy trees that no longer have a consumer. Cleanup happens on every
        // boot so a stale tree from an older build cannot confuse the index.
        val legacy = File(app.cacheDir, "virtual")
        if (legacy.exists()) {
            legacy.deleteRecursively()
            EngineLog.i(TAG, "migrate: removed legacy virtual tree")
        }
    }

    // ---- system tree -------------------------------------------------------

    fun systemDir(): File = File(root, "system").apply { mkdirs() }

    fun systemAccountsDir(): File = File(systemDir(), "accounts").apply { mkdirs() }

    fun systemUidDir(): File = File(systemDir(), "uid").apply { mkdirs() }

    fun systemUserDir(): File = File(systemDir(), "user").apply { mkdirs() }

    fun systemSharedUserDir(): File = File(systemDir(), "shared-user").apply { mkdirs() }

    fun fakeLocationConf(): File = File(systemDir(), "fake-location.conf")

    fun packagesIndex(): File = File(systemDir(), "packages.json")

    // ---- data tree -----------------------------------------------------------

    fun dataDir(): File = File(root, "data").apply { mkdirs() }

    fun dataAppDir(packageName: String): File =
        File(dataDir(), "app/$packageName").apply { mkdirs() }

    fun guestApk(packageName: String): File =
        File(dataAppDir(packageName), "base.apk")

    fun guestLibDir(packageName: String): File =
        File(dataAppDir(packageName), "lib").apply { mkdirs() }

    fun guestConf(packageName: String): File =
        File(dataAppDir(packageName), "package.conf")

    fun guestDataDir(uid: Int, packageName: String): File =
        File(File(dataDir(), "user/$uid/$packageName"), "files").apply { mkdirs() }

    fun guestDataLegacy(uid: Int, packageName: String): File =
        File(File(dataDir(), "user/$uid/$packageName"), "cache").apply { mkdirs() }

    fun guestDataDe(uid: Int, packageName: String): File =
        File(File(dataDir(), "user_de/$uid/$packageName"), "files").apply { mkdirs() }

    // ---- external tree ------------------------------------------------------

    fun externalRoot(): File = File(root, "externalRoot").apply { mkdirs() }

    fun externalStorage(uid: Int): File =
        File(externalRoot(), "storage/emulated/$uid").apply { mkdirs() }

    fun guestExternal(uid: Int, packageName: String): File =
        File(File(externalStorage(uid), "Android/data"), packageName).apply { mkdirs() }

    // ---- guest-visible path names (the policy keys) ------------------------

    /** Guest-visible data dir: `/data/data/<pkg>`. */
    fun guestDataPath(packageName: String): String = "/data/data/$packageName"

    /** Guest-visible legacy data dir: `/data/user/<uid>/<pkg>`. */
    fun guestDataLegacyPath(uid: Int, packageName: String): String =
        "/data/user/$uid/$packageName"

    /** Guest-visible data-de dir: `/data/user_de/<uid>/<pkg>`. */
    fun guestDataDePath(uid: Int, packageName: String): String =
        "/data/user_de/$uid/$packageName"

    /** Guest-visible external dir: `/sdcard/Android/data/<pkg>`. */
    fun guestExternalPath(packageName: String): String =
        "/sdcard/Android/data/$packageName"
}
