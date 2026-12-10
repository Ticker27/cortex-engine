package com.cortex.engine.core.storage

import android.content.Context
import java.io.File
import java.io.IOException
import java.util.Locale

/**
 * On-device storage layout.
 *
 * Mirrors the reference engine's tree so tooling and habits transfer:
 *
 *     <app data>/root/
 *       system/{accounts.conf, uid.conf, user.conf, shared-user.conf, fake-location.conf}
 *       data/app/<pkg>/{base.apk, lib, package.conf}
 *       data/user/<userId>/<pkg>/{files, cache, databases, lib}
 *       data/user_de/<userId>/<pkg>
 *       data/user/<userId>/
 *       cache/
 *       proc/<pid>/
 *
 * The host never exposes its own `files/` paths to a guest: a guest sees
 * `/data/user/0/<pkg>` and `/data/app/<pkg>/base.apk`, and the IO policy maps
 * those onto the real directories below [root].
 */
object RootLayout {

    /** `<data dir>/root` — the same anchor the reference uses (cacheDir.parent). */
    fun root(context: Context): File =
        File(context.cacheDir.parentFile ?: context.filesDir, "root")

    /** Secondary "external" tree, used for `/storage/emulated/<user>` mapping. */
    fun externalRoot(context: Context): File =
        context.getExternalFilesDir("root") ?: File(root(context), "external")

    fun system(context: Context): File = File(root(context), "system")

    fun data(context: Context): File = File(root(context), "data")

    fun cache(context: Context): File = File(root(context), "cache")

    fun proc(context: Context): File = File(root(context), "proc")

    fun procDir(context: Context, pid: Int): File =
        ensureDirectory(File(proc(context), pid.toString()))

    // --- packages ---------------------------------------------------------

    fun appDir(context: Context, packageName: String): File =
        File(root(context), "data/app/$packageName")

    fun apk(context: Context, packageName: String): File =
        File(appDir(context, packageName), "base.apk")

    fun appLib(context: Context, packageName: String): File =
        File(appDir(context, packageName), "lib")

    fun packageConf(context: Context, packageName: String): File =
        File(appDir(context, packageName), "package.conf")

    // --- per-user data ----------------------------------------------------

    fun userRoot(context: Context, userId: Int): File =
        File(root(context), "data/user/$userId")

    fun userData(context: Context, packageName: String, userId: Int): File =
        File(userRoot(context, userId), packageName)

    fun userFiles(context: Context, packageName: String, userId: Int): File =
        File(userData(context, packageName, userId), "files")

    fun userCache(context: Context, packageName: String, userId: Int): File =
        File(userData(context, packageName, userId), "cache")

    fun userDatabases(context: Context, packageName: String, userId: Int): File =
        File(userData(context, packageName, userId), "databases")

    fun userLib(context: Context, packageName: String, userId: Int): File =
        File(userData(context, packageName, userId), "lib")

    fun userDe(context: Context, packageName: String, userId: Int): File =
        File(root(context), "data/user_de/$userId/$packageName")

    fun externalData(context: Context, packageName: String, userId: Int): File =
        File(
            externalRoot(context),
            String.format(Locale.ENGLISH, "storage/emulated/%d/Android/data/%s", userId, packageName),
        )

    // --- system conf ------------------------------------------------------

    fun accountsConf(context: Context): File = File(system(context), "accounts.conf")
    fun uidConf(context: Context): File = File(system(context), "uid.conf")
    fun userConf(context: Context): File = File(system(context), "user.conf")
    fun sharedUserConf(context: Context): File = File(system(context), "shared-user.conf")
    fun fakeLocationConf(context: Context): File = File(system(context), "fake-location.conf")

    /**
     * Creates the canonical internal shell directories and fails loudly when
     * the filesystem cannot provide them. Legacy directories are never deleted
     * or recreated here.
     */
    fun prepare(context: Context) {
        listOf(
            root(context),
            system(context),
            data(context),
            cache(context),
            proc(context),
            File(data(context), "app"),
            userRoot(context, 0),
        ).forEach(::ensureDirectory)
    }

    private fun ensureDirectory(directory: File): File {
        if (directory.exists()) {
            if (!directory.isDirectory) {
                throw IOException("storage path is not a directory: ${directory.absolutePath}")
            }
            return directory
        }
        if (!directory.mkdirs() && !directory.isDirectory) {
            throw IOException("cannot create storage directory: ${directory.absolutePath}")
        }
        return directory
    }

    /**
     * Paths as the guest sees them. These are the strings the IO policy maps,
     * so they must be built in one place.
     */
    fun guestAppDir(packageName: String): String = "/data/app/$packageName"

    fun guestApk(packageName: String): String = guestAppDir(packageName) + "/base.apk"

    fun guestData(packageName: String, userId: Int): String =
        String.format(Locale.ENGLISH, "/data/user/%d/%s", userId, packageName)

    fun guestDataLegacy(packageName: String): String = "/data/data/$packageName"

    fun guestDataDe(packageName: String, userId: Int): String =
        String.format(Locale.ENGLISH, "/data/user_de/%d/%s", userId, packageName)

    fun guestExternal(packageName: String, userId: Int): String =
        String.format(Locale.ENGLISH, "/storage/emulated/%d/Android/data/%s", userId, packageName)
}
