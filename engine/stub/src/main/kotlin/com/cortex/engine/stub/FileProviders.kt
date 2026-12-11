package com.cortex.engine.stub

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException

/**
 * Minimal file provider, structurally identical to the two providers the
 * reference engine declares:
 *
 *   <pkg>.fileprovider        (androidx-style, host scratch files)
 *   <pkg>.helper.FileProvider (engine-owned files under the guest data dir)
 *
 * The platform's FileProvider class needs the androidx dependency and a
 * `file_paths` XML; the engine only ever shares files it created itself, so the
 * mapping is explicit: `content://<authority>/<path>` -> `<base>/<path>`.
 */
abstract class BaseFileProvider : ContentProvider() {

    protected abstract fun baseDir(): File

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val target = resolve(uri) ?: throw FileNotFoundException(uri.toString())
        val flags = when (mode) {
            "r" -> ParcelFileDescriptor.MODE_READ_ONLY
            "w", "wt" -> ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE
            "wa" -> ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_APPEND
            else -> ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE
        }
        return ParcelFileDescriptor.open(target, flags)
    }

    private fun resolve(uri: Uri): File? {
        val base = baseDir().canonicalFile
        val relative = uri.path?.trimStart('/') ?: return null
        val target = File(base, relative).canonicalFile
        // Never hand out anything outside the base directory.
        if (!target.path.startsWith(base.path)) return null
        return target
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}

/** Host scratch area: `filesDir/shared`. */
class AppFileProvider : BaseFileProvider() {
    override fun baseDir(): File = File(context!!.filesDir, "shared").apply { mkdirs() }
}

/** Engine-owned area: `filesDir/engine/shared`. */
class HelperFileProvider : BaseFileProvider() {
    override fun baseDir(): File = File(context!!.filesDir, "engine/shared").apply { mkdirs() }
}
