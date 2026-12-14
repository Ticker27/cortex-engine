package com.cortex.engine.core

import android.util.Log

/**
 * The only Java↔C++ surface of the engine.
 *
 * Every method degrades to a no-op when the shared library is missing so that a
 * host built without the NDK still starts and can be unit-tested; the failure is
 * reported once through [available] instead of crashing on first touch.
 */
object Native {

    private const val TAG = "Cortex.Native"

    @Volatile
    var available: Boolean = false
        private set

    init {
        available = try {
            System.loadLibrary("cortex")
            true
        } catch (t: UnsatisfiedLinkError) {
            Log.w(TAG, "libcortex.so missing: native layer disabled", t)
            false
        }
    }

    /** @return true when the native layer accepted the SDK level. */
    fun init(sdkInt: Int): Boolean = if (available) nativeInit(sdkInt) else false

    fun addIoRule(from: String, to: String, uid: Int, flags: Int) {
        if (available) nativeAddIoRule(from, to, uid, flags)
    }

    fun removeIoRule(from: String, uid: Int): Boolean =
        available && nativeRemoveIoRule(from, uid)

    fun translate(path: String): String =
        if (available) nativeTranslate(path) ?: path else path

    fun isDenied(path: String): Boolean = available && nativeIsDenied(path)

    fun clearIoRules() {
        if (available) nativeClearIoRules()
    }

    fun ioRuleCount(): Int = if (available) nativeIoRuleCount() else 0

    /** Installs the syscall hooks. Idempotent, safe to call per process. */
    fun installHooks(): Boolean = available && nativeInstallHooks()

    fun setCallback(callback: Any?) {
        if (available) nativeSetCallback(callback)
    }

    // --- JNI reflection bridge (not subject to hidden-API filtering) ---------

    fun getField(target: Any, name: String, signatures: Array<String>): Any? =
        if (available) nativeGetField(target, name, signatures) else null

    fun setField(
        target: Any,
        name: String,
        signatures: Array<String>,
        value: Any?,
    ): Boolean = available && nativeSetField(target, name, signatures, value)

    fun callStaticVoid(
        target: Class<*>,
        name: String,
        signature: String,
        args: Array<Any?>? = null,
    ): Boolean = available && nativeCallStaticVoid(target, name, signature, args)

    fun callObject(
        target: Any,
        name: String,
        signature: String,
        args: Array<Any?>? = null,
    ): Any? = if (available) nativeCallObject(target, name, signature, args) else null

    fun callVoid(
        target: Any,
        name: String,
        signature: String,
        args: Array<Any?>? = null,
    ): Boolean = available && nativeCallVoid(target, name, signature, args)

    // --- native -------------------------------------------------------------

    private external fun nativeInit(sdkInt: Int): Boolean
    private external fun nativeAddIoRule(from: String, to: String, uid: Int, flags: Int)
    private external fun nativeRemoveIoRule(from: String, uid: Int): Boolean
    private external fun nativeTranslate(path: String): String?
    private external fun nativeIsDenied(path: String): Boolean
    private external fun nativeClearIoRules()
    private external fun nativeIoRuleCount(): Int
    private external fun nativeInstallHooks(): Boolean
    private external fun nativeSetCallback(callback: Any?)
    private external fun nativeGetField(target: Any, name: String, signatures: Array<String>): Any?
    private external fun nativeSetField(
        target: Any,
        name: String,
        signatures: Array<String>,
        value: Any?,
    ): Boolean
    private external fun nativeCallStaticVoid(
        target: Class<*>,
        name: String,
        signature: String,
        args: Array<Any?>?,
    ): Boolean
    private external fun nativeCallObject(
        target: Any,
        name: String,
        signature: String,
        args: Array<Any?>?,
    ): Any?
    private external fun nativeCallVoid(
        target: Any,
        name: String,
        signature: String,
        args: Array<Any?>?,
    ): Boolean
}
