package com.cortex.engine.core.activity

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import com.cortex.engine.core.Engine
import com.cortex.engine.core.EngineLog
import com.cortex.engine.core.Native
import com.cortex.engine.core.apps.GuestClassLoaders
import java.lang.reflect.Field
import java.util.concurrent.ConcurrentHashMap

/**
 * Guest `Application` instances, one per package per slot.
 *
 * The framework still creates the host Application (no bindApplication hook yet),
 * so the engine has to build the guest one itself. `Application.attach(Context)`
 * is package-private across releases; when reflection refuses it, `attachBaseContext`
 * is used instead, which is enough for `getResources`/`getPackageName`/`onCreate`.
 *
 * Everything here is best-effort: a guest that cannot be constructed keeps the
 * host Application, which is the same behaviour as before this class existed.
 */
object GuestApplications {

    private const val TAG = "Cortex.GuestApp"

    private val cache = ConcurrentHashMap<String, Application>()

    /** Attach a guest Application to the activity that is about to run onCreate. */
    fun attachTo(activity: android.app.Activity, apk: String, pkg: String, dataDir: String, libDir: String) {
        if (apk.isEmpty()) return
        val app = cache[pkg] ?: create(apk, pkg, dataDir, libDir) ?: return
        runCatching {
            fieldInHierarchy(activity.javaClass, "mApplication")?.apply {
                isAccessible = true
                set(activity, app)
                EngineLog.i(TAG, "activity application -> ${app.javaClass.name} ($pkg)")
            }
        }.onFailure { EngineLog.w(TAG, "cannot set Activity.mApplication", it) }
    }

    private fun create(apk: String, pkg: String, dataDir: String, libDir: String): Application? {
        return runCatching {
            val loader = GuestClassLoaders.loaderFor(null, apk, dataDir, libDir)
            val className = guestApplicationClass(apk) ?: Application::class.java.name
            val app = Class.forName(className, true, loader)
                .getDeclaredConstructor()
                .newInstance() as Application

            val context = GuestContext.contextForApplication(apk, pkg, dataDir, libDir)
            val attached = runCatching {
                Application::class.java
                    .getDeclaredMethod("attach", Context::class.java)
                    .apply { isAccessible = true }
                    .invoke(app, context)
            }.isSuccess
            if (!attached) {
                runCatching {
                    android.content.ContextWrapper::class.java
                        .getDeclaredMethod("attachBaseContext", Context::class.java)
                        .apply { isAccessible = true }
                        .invoke(app, context)
                }.onFailure { EngineLog.w(TAG, "attachBaseContext failed for $pkg", it) }
            }

            runCatching { app.onCreate() }
                .onFailure { EngineLog.w(TAG, "guest Application.onCreate threw ($pkg)", it) }

            cache[pkg] = app
            EngineLog.i(TAG, "guest application created: $className ($pkg, attach=$attached)")
            app
        }.onFailure { EngineLog.w(TAG, "guest application unavailable ($pkg)", it) }.getOrNull()
    }

    private fun guestApplicationClass(apk: String): String? = runCatching {
        Engine.context.packageManager
            .getPackageArchiveInfo(apk, PackageManager.GET_META_DATA)
            ?.applicationInfo
            ?.className
            ?.takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun fieldInHierarchy(start: Class<*>, name: String): Field? {
        var type: Class<*>? = start
        while (type != null && type != Any::class.java) {
            runCatching { type.getDeclaredField(name) }.getOrNull()?.let { return it }
            type = type.superclass
        }
        return null
    }

    internal fun reset() = cache.clear()
}
