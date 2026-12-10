package com.cortex.engine.core.activity

import android.content.Context
import android.util.Log
import com.cortex.engine.core.ClientConfig
import java.io.File

/**
 * Preloads the guest's native libraries into the slot process.
 *
 * The guest Application's static initialiser calls obfuscated native methods
 * (`qwerty.asdfgh.zxcvbn.lkjhgf()` and friends) that live in its own `.so` files.
 * Those methods only exist once the libraries are mapped, and the guest expects
 * them to be mapped before any of its classes are initialised — in a stock
 * process the dynamic linker does that from the APK's `lib/<abi>` directory.
 *
 * A virtual process has no such entry in its linker namespace, so the libraries
 * are loaded explicitly, dependencies first. `System.load` with an absolute path
 * is used (not `loadLibrary`) so the guest's own class loader cannot resolve the
 * name against the host's search path.
 */
object GuestNativeLibs {

    private const val TAG = "Cortex.GuestLibs"

    /** Libraries that must be mapped before anything that links against them. */
    private val FIRST = listOf("libc++_shared.so", "libc.so", "libm.so", "libdl.so")

    @Volatile
    private var loadedFor: String? = null

    fun preload(context: Context, config: ClientConfig): Int {
        val key = config.packageName + "|" + config.nativeLibDir
        if (loadedFor == key) return 0

        val dir = File(config.nativeLibDir)
        if (!dir.isDirectory) {
            Log.w(TAG, "native lib dir missing: ${config.nativeLibDir}")
            return 0
        }

        val all = dir.listFiles { file -> file.isFile && file.name.endsWith(".so") }
            ?.sortedBy { it.name }
            ?: return 0
        if (all.isEmpty()) {
            Log.w(TAG, "no .so files in ${dir.absolutePath}")
            return 0
        }

        val ordered = ArrayList<File>(all.size)
        FIRST.forEach { wanted ->
            all.firstOrNull { it.name == wanted }?.let { ordered += it }
        }
        all.filterNot { it in ordered }.forEach { ordered += it }

        var count = 0
        val failures = ArrayList<String>()
        ordered.forEach { lib ->
            val ok = runCatching { System.load(lib.absolutePath) }
                .onFailure { failures += "${lib.name}: ${it.javaClass.simpleName} ${it.message.orEmpty().take(80)}" }
                .isSuccess
            if (ok) count++
        }

        if (failures.isNotEmpty()) {
            Log.w(TAG, "preload ${count}/${ordered.size}; skipped: ${failures.joinToString("; ")}")
        } else {
            Log.i(TAG, "preload ${count}/${ordered.size} libs from ${dir.absolutePath}")
        }
        if (count > 0) loadedFor = key
        return count
    }

    internal fun reset() = run { loadedFor = null }
}
