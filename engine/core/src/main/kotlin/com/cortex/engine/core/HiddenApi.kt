package com.cortex.engine.core

/**
 * Runtime exemption for @hide framework members (Instrumentation.execStartActivity,
 * Application.attach, ActivityThread internals).
 *
 * The engine compiles against the public SDK. A few members it needs are hidden
 * from that SDK, so the calls are made reflectively and the class loader has to
 * allow looking them up. On devices where the exemption cannot be installed the
 * calls fail closed and are logged; nothing else in the engine depends on it.
 */
object HiddenApi {

    private const val TAG = "Cortex.HiddenApi"

    @Volatile
    var isUnsealed: Boolean = false
        private set

    /**
     * Calls VMRuntime.setHiddenApiExemptions(["L", ...]) through reflection.
     * Works on most 9-14 builds; returns false (and keeps running) otherwise.
     */
    fun unseal(): Boolean {
        if (isUnsealed) return true
        synchronized(this) {
            if (isUnsealed) return true
            isUnsealed = try {
                val vmRuntime = Class.forName("dalvik.system.VMRuntime")
                val prefixes = arrayOf(
                    "L",
                    "Landroid/app/",
                    "Landroid/app/ActivityThread",
                    "Landroid/app/Instrumentation",
                    "Landroid/app/Application",
                    "Landroid/content/",
                    "Landroid/os/",
                    "Lcom/android/",
                )
                if (Native.callStaticVoid(
                        vmRuntime,
                        "setHiddenApiExemptions",
                        "([Ljava/lang/String;)V",
                        arrayOf<Any?>(prefixes),
                    )
                ) {
                    EngineLog.i(TAG, "hidden API exemptions installed (jni)")
                    return true
                }
                val runtime = vmRuntime.getDeclaredMethod("getRuntime").invoke(null)
                    ?: return false.also { EngineLog.w(TAG, "VMRuntime.getRuntime() = null") }
                val setter = vmRuntime.getDeclaredMethod(
                    "setHiddenApiExemptions",
                    Array<String>::class.java,
                )
                setter.isAccessible = true
                // Prefixes cover everything this engine reflects into.
                setter.invoke(
                    runtime,
                    arrayOf(
                        "L",
                        "Landroid/app/",
                        "Landroid/app/ActivityThread",
                        "Landroid/app/Instrumentation",
                        "Landroid/app/Application",
                        "Landroid/content/",
                        "Landroid/os/",
                        "Lcom/android/",
                    ),
                )
                EngineLog.i(TAG, "hidden API exemptions installed")
                true
            } catch (t: Throwable) {
                EngineLog.w(
                    TAG,
                    "unseal failed (${t.javaClass.simpleName}: ${t.message}); " +
                        "hidden members will fall back to public paths",
                )
                false
            }
            return isUnsealed
        }
    }
}
