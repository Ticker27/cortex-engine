package com.cortex.engine.core

import android.util.Log

/**
 * JNI bridge to `libengine.so`.
 *
 * Every native call goes through this object. It is a thin, stateless shim:
 * no caching, no business logic, no assumptions about call order. The Kotlin
 * side owns the rule set; the native side owns the enforcement.
 */
object Native {

    private const val TAG = "Cortex.Native"
    private const val LIB_NAME = "engine"

    init {
        runCatching { System.loadLibrary(LIB_NAME) }.onFailure {
            Log.e(TAG, "failed to load $LIB_NAME", it)
            throw it
        }
    }

    // ---- io_policy mirror --------------------------------------------------

    /** Mirrors a Kotlin-side rule into the native hook table. */
    fun addIoRule(from: String, to: String, uid: Int, flags: Int) {
        nativeAddIoRule(from, to, uid, flags)
    }

    /** Removes a rule from the native table. */
    fun removeIoRule(from: String, uid: Int): Boolean =
        nativeRemoveIoRule(from, uid)

    /** Translate [path] using the native rule set (same logic, native-side). */
    fun translatePath(path: String, uid: Int): String =
        nativeTranslatePath(path, uid) ?: path

    /** True when the native rule set denies [path]. */
    fun isDenied(path: String, uid: Int): Boolean = nativeIsDenied(path, uid)

    fun clearIoRules() = nativeClearIoRules()

    fun ioRuleCount(): Int = nativeIoRuleCount()

    // ---- syscall hooks ----------------------------------------------------

    fun installSyscallHooks(): Boolean = nativeInstallSyscallHooks()

    fun uninstallSyscallHooks() = nativeUninstallSyscallHooks()

    fun isSyscallHooksInstalled(): Boolean = nativeIsSyscallHooksInstalled()

    // ---- engine identity --------------------------------------------------

    fun engineVersion(): String = nativeEngineVersion()

    // ---- native method declarations (must match jni_bridge.cpp) ------------

    private external fun nativeAddIoRule(from: String, to: String, uid: Int, flags: Int)
    private external fun nativeRemoveIoRule(from: String, uid: Int): Boolean
    private external fun nativeTranslatePath(path: String, uid: Int): String?
    private external fun nativeIsDenied(path: String, uid: Int): Boolean
    private external fun nativeClearIoRules()
    private external fun nativeIoRuleCount(): Int

    private external fun nativeInstallSyscallHooks(): Boolean
    private external fun nativeUninstallSyscallHooks()
    private external fun nativeIsSyscallHooksInstalled(): Boolean

    private external fun nativeEngineVersion(): String

    /**
     * Called once by [EngineLog] when a native-side message needs to reach the
     * Java log. This is the reverse channel: native → Kotlin.
     */
    @Suppress("unused")
    private fun nativeLog(level: Int, message: String) {
        val log = when (level) {
            'I'.code -> Log.i(TAG, message)
            'W'.code -> Log.w(TAG, message)
            'E'.code -> Log.e(TAG, message)
            else -> Log.d(TAG, message)
        }
        // `log` is the result of the branch; discard.
    }
}
