package com.cortex.engine.core.activity

import android.app.Activity
import android.app.ActivityThread
import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import com.cortex.engine.core.ClientConfig
import com.cortex.engine.core.Engine
import com.cortex.engine.core.EngineLog

/**
 * The Instrumentation installed in the slot process.
 *
 * The host's `ActivityThread` uses the Instrumentation to create Activities,
 * start them, and manage their lifecycle. By replacing the host's
 * Instrumentation with this one, we control how guest Activities are created
 * and what Context they are handed.
 *
 * The key override is [newActivity]: instead of instantiating the Activity
 * class from the host class loader, we load it from the guest class loader and
 * hand it a [GuestContextWrapper] so the Activity sees itself as running in
 * its own package.
 *
 * The other Instrumentation methods (startActivitySync, callActivityOnCreate,
 * etc.) are forwarded to the default behavior, which is correct: the system
 * still drives the lifecycle, we only control instantiation and Context.
 */
class EngineInstrumentation(
    private val thread: ActivityThread,
) : Instrumentation() {

    private val tag = "Cortex.Instrumentation"

    override fun newActivity(
        cl: ClassLoader,
        clazzName: String,
        intent: Intent,
    ): Activity {
        // The guest class loader is set up by GuestClassLoaders during attach.
        // We use it to load the Activity class, then instantiate it.
        val guestLoader = com.cortex.engine.core.apps.GuestClassLoaders.loaderFor(
            Engine.clientConfig ?: error("Engine.clientConfig not set"),
        )

        val activityClass = guestLoader.loadClass(clazzName)
        val activity = activityClass.getDeclaredConstructor().newInstance() as Activity

        // Hand the Activity a guest Context so it sees its own package.
        val config = Engine.clientConfig!!
        val wrapper = GuestContextWrapper(thread.systemContext, config)
        activity.attach(
            wrapper,
            thread,
            thread.application,
            activityClass.name,
            activity,
            intent,
            null,
        )

        EngineLog.d(tag, "created guest activity $clazzName for ${config.packageName}")
        return activity
    }

    override fun startActivitySync(intent: Intent): Activity {
        // Forward to the default implementation, which drives the activity
        // through the normal system path. The newActivity override above
        // controls how the Activity is instantiated.
        return super.startActivitySync(intent)
    }

    override fun callActivityOnCreate(activity: Activity, savedInstanceState: android.os.Bundle?) {
        // Forward to the default. The guest Activity's onCreate is called by
        // the system; we do not intercept it.
        super.callActivityOnCreate(activity, savedInstanceState)
    }

    override fun callActivityOnResume(activity: Activity) {
        super.callActivityOnResume(activity)
    }

    override fun callActivityOnPause(activity: Activity) {
        super.callActivityOnPause(activity)
    }

    override fun callActivityOnStop(activity: Activity) {
        super.callActivityOnStop(activity)
    }

    override fun callActivityOnDestroy(activity: Activity) {
        super.callActivityOnDestroy(activity)
    }

    override fun callActivityOnRestart(activity: Activity) {
        super.callActivityOnRestart(activity)
    }

    override fun callActivityOnStart(activity: Activity) {
        super.callActivityOnStart(activity)
    }

    override fun callActivityOnPostCreate(activity: Activity, savedInstanceState: android.os.Bundle?) {
        super.callActivityOnPostCreate(activity, savedInstanceState)
    }

    override fun callActivityOnPostResume(activity: Activity) {
        super.callActivityOnPostResume(activity)
    }

    override fun callActivityOnRetainNonConfigurationInstance(activity: Activity) {
        super.callActivityOnRetainNonConfigurationInstance(activity)
    }

    override fun callActivityOnSaveInstanceState(activity: Activity, outState: android.os.Bundle) {
        super.callActivityOnSaveInstanceState(activity, outState)
    }

    override fun callActivityOnConfigurationChanged(activity: Activity, newConfig: android.content.res.Configuration) {
        super.callActivityOnConfigurationChanged(activity, newConfig)
    }

    override fun callApplicationOnCreate(app: android.app.Application) {
        super.callApplicationOnCreate(app)
    }
}
