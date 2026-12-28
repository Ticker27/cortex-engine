package com.cortex.engine.core

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Engine log: ring buffer in memory, mirrored to a file, readable from the UI.
 *
 * Device shells are not always available (no Shizuku, no adb, no log viewer), and
 * a failure that only exists in `logcat` costs a build cycle to read. The ring is
 * what the diagnostics screen shows; the file is what survives a process death.
 */
object EngineLog {

    private const val CAPACITY = 400
    private const val FILE_LIMIT_BYTES = 512 * 1024

    private val ring = ArrayDeque<String>(CAPACITY)
    private val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    @Volatile
    private var sink: File? = null

    fun install(context: Context) {
        // Lives outside `files/virtual/`: RootLayout.migrate() deletes that tree
        // on every boot, and the log used to be written there — the file died the
        // moment it was created.
        val dir = File(context.filesDir, "engine/logs").apply { mkdirs() }
        sink = File(dir, "engine.log")
    }

    fun d(tag: String, message: String, error: Throwable? = null) = record(tag, 'D', message, error)
    fun i(tag: String, message: String, error: Throwable? = null) = record(tag, 'I', message, error)
    fun w(tag: String, message: String, error: Throwable? = null) = record(tag, 'W', message, error)
    fun e(tag: String, message: String, error: Throwable? = null) = record(tag, 'E', message, error)

    private fun record(tag: String, level: Char, message: String, error: Throwable?) {
        val line = "${time.format(Date())} $level/$tag: $message"
        synchronized(ring) {
            if (ring.size == CAPACITY) ring.removeFirst()
            ring.addLast(line)
        }

        when (level) {
            'D' -> Log.d(tag, message)
            'I' -> Log.i(tag, message)
            'W' -> if (error != null) Log.w(tag, message, error) else Log.w(tag, message)
            else -> Log.e(tag, message, error)
        }

        val file = sink ?: return
        runCatching {
            if (file.length() > FILE_LIMIT_BYTES) file.delete()
            file.appendText(line + "\n")
            if (error != null) {
                file.appendText(Log.getStackTraceString(error) + "\n")
            }
        }
    }

    /** Newest last. */
    fun snapshot(limit: Int = 120): List<String> = synchronized(ring) {
        ring.toList().takeLast(limit)
    }

    fun clear() {
        synchronized(ring) { ring.clear() }
        sink?.delete()
    }

    fun file(): File? = sink
}
