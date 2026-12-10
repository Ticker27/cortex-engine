package com.cortex.engine.core.storage

import android.content.Context
import java.io.File

/**
 * The three files under `root/system/` (uid, user, shared-user), written in the reference engine's
 * binary layout.
 *
 * Observed bytes on the reference device (2.2.6):
 *
 *     uid.conf          01 00 00 00  00 00 00 00
 *     user.conf         01 00 00 00  01 00 00 00  00 00 00 00  00 00 00 00
 *                       ff ff ff ff  00 00 00 00  00 00 00 00
 *     shared-user.conf  00 00 00 00
 *
 * Only the single-user, no-shared-uid state is evidenced, so that is exactly
 * what Cortex writes — no invented fields. The files are created once and then
 * left alone, so an operator edit is not clobbered on the next boot.
 */
object SystemConf {

    fun ensure(context: Context) {
        val system = RootLayout.system(context)
        if (!system.exists() && !system.mkdirs() && !system.isDirectory) {
            error("cannot create ${system.absolutePath}")
        }

        writeIfMissing(RootLayout.uidConf(context), listOf(1, 0))
        writeIfMissing(RootLayout.userConf(context), listOf(1, 1, 0, 0, -1, 0, 0))
        writeIfMissing(RootLayout.sharedUserConf(context), listOf(0))
    }

    private fun writeIfMissing(target: File, values: List<Int>) {
        if (target.exists() && target.length() > 0) {
            // Legacy Cortex builds wrote these as text ("appId|pkg|user"). A
            // binary record is always a multiple of 4 bytes and contains no '|'
            // or newline, so any other shape is migrated in place.
            val bytes = runCatching { target.readBytes() }.getOrDefault(ByteArray(0))
            val looksBinary = bytes.isNotEmpty() && bytes.size % 4 == 0 &&
                bytes.none { it == '|'.code.toByte() || it == '\n'.code.toByte() }
            if (looksBinary) return
            EngineLogLite.log("migrating legacy text ${target.name} to binary")
        }
        PrototypeConf.writeInts(target, values)
    }

    /** Keeps this file free of an EngineLog dependency cycle. */
    private object EngineLogLite {
        fun log(message: String) {
            runCatching { android.util.Log.i("Cortex.SystemConf", message) }
        }
    }

    /** Diagnostics: the ints currently on disk, for the status screen. */
    fun snapshot(context: Context): Map<String, List<Int>> = linkedMapOf(
        "uid.conf" to PrototypeConf.readInts(RootLayout.uidConf(context)),
        "user.conf" to PrototypeConf.readInts(RootLayout.userConf(context)),
        "shared-user.conf" to PrototypeConf.readInts(RootLayout.sharedUserConf(context)),
    )
}
