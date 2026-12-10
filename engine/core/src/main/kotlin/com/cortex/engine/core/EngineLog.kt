package com.cortex.engine.core

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.cortex.engine.core.storage.RootLayout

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

    private val sinkLock = Any()

    /** Installs a process-specific sink outside every legacy migration tree. */
    fun install(context: Context, processName: String) {
        val safeName = processName.replace(Regex("[^A-Za-z0-9_.-]"), "_").ifBlank { "main" }
        val fileName = "engine-$safeName.log"
        sink = try {
            createSink(File(RootLayout.system(context), "logs"), fileName)
        } catch (primary: Throwable) {
            Log.w("Cortex.EngineLog", "primary log path unavailable; using filesDir fallback", primary)
            runCatching { createSink(File(context.filesDir, "logs"), fileName) }
                .onFailure { Log.w("Cortex.EngineLog", "file log unavailable; using ring buffer and logcat", it) }
                .getOrNull()
        }
    }

    private fun createSink(directory: File, fileName: String): File {
        if (!directory.exists() && !directory.mkdirs() && !directory.isDirectory) {
            error("cannot create log directory: ${directory.absolutePath}")
        }
        check(directory.isDirectory) { "log path is not a directory: ${directory.absolutePath}" }
        return File(directory, fileName)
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
        synchronized(sinkLock) {
            runCatching {
                if (file.length() > FILE_LIMIT_BYTES) file.delete()
                file.appendText(line + "\n")
                if (error != null) file.appendText(Log.getStackTraceString(error) + "\n")
            }.onFailure { Log.w("Cortex.EngineLog", "file log write failed", it) }
        }
    }

    /** Newest last. */
    fun snapshot(limit: Int = 120): List<String> = synchronized(ring) {
        ring.toList().takeLast(limit)
    }

    fun clear() {
        synchronized(ring) { ring.clear() }
        synchronized(sinkLock) { sink?.delete() }
    }

    fun file(): File? = sink
}
