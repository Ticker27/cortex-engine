package com.cortex.engine.core.activity

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.os.Bundle
import com.cortex.engine.core.EngineLog
import com.cortex.engine.core.Engine
import java.lang.reflect.Field

/**
 * Instrumentation that swaps a stub activity for the guest one.
 *
 * ActivityThread asks the Instrumentation for the instance it should launch, so
 * returning a different object here means the manifest declaration
 * (`ProxyActivity$P0`) never runs its own onCreate — the guest class does, with
 * the guest class loader, still inside the slot process the framework spawned.
 */
class EngineInstrumentation : Instrumentation() {

    private val tag = "Cortex.Instr"

    override fun newActivity(cl: ClassLoader?, className: String?, intent: Intent?): Activity {
        GuestIntent.guestClass(intent)?.let { guest ->
            // Instrumentation.getContext() is null until the framework fills it,
            // and on API 36 the backing field is not reachable by name. The
            // engine already holds the application, which is the loader root we
            // need for the probe case.
            val loader = GuestActivityFactory.loaderFor(intent, Engine.context.classLoader)
            val activity = GuestActivityFactory.create(guest, loader)
            EngineLog.i(tag, "guest activity instantiated: $guest -> ${activity.javaClass.name}")
            return activity
        }

        val name = className ?: intent?.component?.className
            ?: error("newActivity without a class name")
        return super.newActivity(cl, name, intent)
    }

    override fun callActivityOnCreate(activity: Activity, icicle: Bundle?) {
        EngineLog.d(tag, "create ${activity.javaClass.name}")

        // Last point before the guest's onCreate where mBase can be replaced.
        val intent = activity.intent
        val apk = GuestIntent.apkPath(intent)
        if (apk != null) {
            val pkg = GuestIntent.guestPackage(intent) ?: activity.packageName
            GuestContext.wrap(
                activity,
                apk,
                pkg,
                GuestIntent.dataDir(intent).orEmpty(),
                guestApkPath = com.cortex.engine.core.storage.RootLayout.guestApk(pkg),
            )
        }

        // B5b: track the hosted guest activity so destroy releases the slot
        // and an engine stop can finish it.
        com.cortex.engine.core.ProxyBridge.onGuestActivityCreated(activity)

        super.callActivityOnCreate(activity, icicle)
    }

    override fun callActivityOnDestroy(activity: Activity) {
        com.cortex.engine.core.ProxyBridge.onGuestActivityDestroyed(activity)
        super.callActivityOnDestroy(activity)
    }

    /**
     * Copy the state the framework expects an Instrumentation to hold.
     *
     * A fresh Instrumentation has a null thread and context; leaving them null
     * makes every later call (`execStartActivity`) throw.
     */
    fun inheritFrom(base: Instrumentation) {
        // Only the fields the framework actually reads on API 28–36. Anything
        // else (mComponent, mMessageQueue) was removed upstream and only
        // produced noise in the log.
        copy(base, "mThread")
        copy(base, "mInstrContext")
        copy(base, "mAppContext")
    }

    private fun copy(base: Instrumentation, field: String) {
        try {
            val f: Field = Instrumentation::class.java.getDeclaredField(field)
            f.isAccessible = true
            f.set(this, f.get(base))
        } catch (t: NoSuchFieldException) {
            // Field removed in this release; nothing to inherit.
            EngineLog.d(tag, "field $field not present")
        } catch (t: Throwable) {
            EngineLog.w(tag, "cannot inherit $field", t)
        }
    }
}
