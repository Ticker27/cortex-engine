package com.cortex.engine.core.activity

import android.util.Log
import com.cortex.engine.core.ClientConfig
import java.io.File

/**
 * Maps the guest's native libraries before any guest class is initialised.
 *
 * The guest's `ContentProvider`s call JNI methods during `onCreate`
 * (`DekuContentProvider` in the 8 Ball Pool case), and those methods only exist
 * after the library that registers them has been loaded. In a stock process the
 * dynamic linker has already mapped everything from `lib/<abi>`; a virtual
 * process has to do it explicitly.
 *
 * Loading order matters: the C++ runtime first, then the loader/anti-tamper
 * library, then the big game module, then the rest. Each step is logged before
 * it runs, so a library that takes the process down is identifiable from the
 * last line in logcat.
 */
object GuestNativeLibs {

    private const val TAG = "Cortex.GuestLibs"

    /** Highest priority first; the game module is what registers the JNI table. */
    private val PRIORITY = listOf("libc++_shared.so")

    /**
     * Libraries that must not be loaded into a virtual process.
     *
     * `libloader.so` is an anti-tamper loader: mapped outside a stock process it
     * aborts the process while loading (device evidence: the log stops on its
     * `loading` line and the slot dies with no Java exception). The game module
     * is loaded directly instead.
     */
    private val SKIP = setOf("libloader.so")

    @Volatile
    private var loadedFor: String? = null

    fun preload(config: ClientConfig): Int {
        val key = config.packageName + "|" + config.nativeLibDir
        if (loadedFor == key) return 0

        val dir = File(config.nativeLibDir)
        if (!dir.isDirectory) {
            Log.w(TAG, "native lib dir missing: ${config.nativeLibDir}")
            return 0
        }
        val libs = dir.listFiles { f -> f.isFile && f.name.endsWith(".so") && f.name !in SKIP }
            ?.sortedWith(
                compareBy<File> { file ->
                    when {
                        file.name in PRIORITY -> PRIORITY.indexOf(file.name)
                        file.name.startsWith("libgame-") -> PRIORITY.size
                        else -> PRIORITY.size + 1
                    }
                }.thenByDescending { it.length() },
            )
            ?: return 0

        if (libs.isEmpty()) {
            Log.w(TAG, "no .so files under ${dir.absolutePath}")
            return 0
        }

        var ok = 0
        libs.forEach { lib ->
            Log.i(TAG, "loading ${lib.name} (${lib.length() / 1024} KiB)")
            val done = runCatching { System.load(lib.absolutePath) }
                .onFailure { Log.w(TAG, "skip ${lib.name}: ${it.javaClass.simpleName}: ${it.message}") }
                .isSuccess
            if (done) ok++
        }
        Log.i(TAG, "preload $ok/${libs.size} from ${dir.absolutePath}")
        if (ok > 0) loadedFor = key
        return ok
    }

    internal fun reset() {
        loadedFor = null
    }
}
