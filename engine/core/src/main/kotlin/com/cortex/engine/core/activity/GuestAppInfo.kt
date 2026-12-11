package com.cortex.engine.core.activity

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import com.cortex.engine.core.ClientConfig
import com.cortex.engine.core.EngineLog
import java.lang.reflect.Field

/**
 * The guest's [ApplicationInfo] as the framework must see it inside the slot.
 *
 * In a stock process `Activity.getApplicationInfo()` and every
 * `System.loadLibrary` resolve through records the platform built for the app
 * that owns the process. In a virtual process those records still describe the
 * **host**, so `nativeLibraryDir` points at `com.cortex/lib/...`; the guest's
 * library is never mapped and its first `native` call dies with
 * `UnsatisfiedLinkError`.
 *
 * VirtualApp fixes this by handing the guest a substitute `ApplicationInfo`.
 * This object builds that substitute and installs it on the three places the
 * framework reads it from.
 */
object GuestAppInfo {

    private const val TAG = "Cortex.GuestAppInfo"

    @Volatile
    private var guest: ApplicationInfo? = null

    @Volatile
    private var boundKey: String? = null

    fun current(): ApplicationInfo? = guest

    fun build(config: ClientConfig): ApplicationInfo {
        val ai = ApplicationInfo()
        ai.packageName = config.packageName
        ai.processName = config.processName
        ai.sourceDir = config.sourceDir
        ai.publicSourceDir = config.sourceDir
        ai.nativeLibraryDir = config.nativeLibDir
        ai.dataDir = config.dataDir
        ai.className = ""
        ai.uid = android.os.Process.myUid()
        ai.flags = ApplicationInfo.FLAG_HAS_CODE or ApplicationInfo.FLAG_ALLOW_CLEAR_USER_DATA
        // Present only on some platform versions; the package parser compares
        // these against sourceDir, so keep them in step when they exist.
        setField(ai, "scanSourceDir", config.sourceDir)
        setField(ai, "scanPublicSourceDir", config.sourceDir)
        return ai
    }

    /** Installs the guest record on `ActivityThread.mBoundApplication`. */
    fun install(config: ClientConfig) {
        val key = config.packageName + "|" + config.nativeLibDir
        if (boundKey == key) return
        synchronized(this) {
            if (boundKey == key) return
            val ai = build(config)
            guest = ai

            var patched = 0
            runCatching {
                val threadClass = Class.forName("android.app.ActivityThread")
                val thread = threadClass.getDeclaredMethod("currentActivityThread")
                    .apply { isAccessible = true }
                    .invoke(null) ?: return@runCatching

                val bindData = threadClass.getDeclaredField("mBoundApplication")
                    .apply { isAccessible = true }
                    .get(thread) ?: return@runCatching

                if (setField(bindData, "appInfo", ai)) patched++
                // LoadedApk carries the same record for non-Activity callers.
                val loadedApk = runCatching {
                    bindData.javaClass.getField("info").get(bindData)
                }.getOrNull()
                if (loadedApk != null && setField(loadedApk, "mApplicationInfo", ai)) patched++
            }.onFailure { EngineLog.w(TAG, "mBoundApplication patch failed", it) }

            boundKey = key
            EngineLog.i(TAG, "guest ApplicationInfo installed (fields=$patched, lib=${config.nativeLibDir})")
        }
    }

    /** Applies the guest record to an Activity that is about to be created. */
    fun applyTo(activity: Activity) {
        val ai = guest ?: return
        setField(activity, "mApplicationInfo", ai)
        GuestApplication.current()?.let { setField(activity, "mApplication", it) }

        // Activity.mActivityInfo → .applicationInfo is what `getApplicationInfo()`
        // and `getPackageName()` ultimately read.
        val activityInfo = runCatching {
            val field = Activity::class.java.getDeclaredField("mActivityInfo")
            field.isAccessible = true
            field.get(activity) as? ActivityInfo
        }.getOrNull()
        if (activityInfo != null) {
            activityInfo.applicationInfo = ai
            activityInfo.packageName = ai.packageName
        }
    }

    private fun setField(target: Any, name: String, value: Any?): Boolean {
        var type: Class<*>? = target.javaClass
        while (type != null) {
            val field: Field? = runCatching { type!!.getDeclaredField(name) }.getOrNull()
            if (field != null) {
                return runCatching {
                    field.isAccessible = true
                    field.set(target, value)
                    true
                }.getOrDefault(false)
            }
            type = type.superclass
        }
        return false
    }

    internal fun reset() {
        guest = null
        boundKey = null
    }
}
