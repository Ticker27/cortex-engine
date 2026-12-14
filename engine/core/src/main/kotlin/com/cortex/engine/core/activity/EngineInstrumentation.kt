package com.cortex.engine.core.activity

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.IBinder
import com.cortex.engine.api.EngineContract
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

    /**
     * Guest `startActivity` for a component that only exists in the guest APK
     * would be rejected by the host PackageManager. The intent is rewritten to
     * this slot's stub and the original class travels in the same extras the
     * launcher uses.
     *
     * Declared with @JvmName because [Instrumentation.execStartActivity] is a
     * @hide member: the JVM override still happens, kotlinc simply cannot see
     * the supertype declaration. Forwarding uses the saved original instance.
     */
    @JvmName("execStartActivity")
    fun proxyExecStartActivity(
        who: Context?,
        contextThread: IBinder?,
        token: IBinder?,
        target: Activity?,
        intent: Intent,
        requestCode: Int,
        options: Bundle?,
    ): Instrumentation.ActivityResult? {
        val config = Engine.clientConfig
        val component = intent.component
        if (config != null && component != null && component.packageName == config.packageName) {
            val guestClass = component.className
            intent.setClassName(
                Engine.context.packageName,
                "com.cortex.engine.stub.ProxyActivity${'$'}P${config.slotId}",
            )
            intent.putExtra(GuestIntent.EXTRA_GUEST_CLASS, guestClass)
            intent.putExtra(GuestIntent.EXTRA_GUEST_PACKAGE, config.packageName)
            intent.putExtra(GuestIntent.EXTRA_GUEST_APK, config.sourceDir)
            intent.putExtra(GuestIntent.EXTRA_GUEST_DATA, config.guestDataDir)
            intent.putExtra(GuestIntent.EXTRA_GUEST_LIB, config.nativeLibDir)
            intent.putExtra(EngineContract.EXTRA_SLOT_ID, config.slotId)
            EngineLog.i(tag, "startActivity -> slot ${config.slotId}: $guestClass")
        }

        val base = ActivityThreadPatcher.originalInstrumentation()
        if (base == null) {
            EngineLog.w(tag, "no original instrumentation; startActivity not forwarded")
            return null
        }
        return try {
            val method = Instrumentation::class.java.getDeclaredMethod(
                "execStartActivity",
                Context::class.java,
                IBinder::class.java,
                IBinder::class.java,
                Activity::class.java,
                Intent::class.java,
                Int::class.javaPrimitiveType,
                Bundle::class.java,
            )
            method.isAccessible = true
            method.invoke(
                base, who, contextThread, token, target, intent, requestCode, options,
            ) as? Instrumentation.ActivityResult
        } catch (t: Throwable) {
            EngineLog.w(
                TAG,
                "execStartActivity forward failed (${t.javaClass.simpleName}: ${t.message})",
            )
            null
        }
    }

    override fun callActivityOnCreate(activity: Activity, icicle: Bundle?) {
        EngineLog.d(tag, "create ${activity.javaClass.name}")

        // Last point before the guest's onCreate where mBase can be replaced.
        val intent = activity.intent
        val apk = GuestIntent.apkPath(intent)
        if (apk != null) {
            val pkg = GuestIntent.guestPackage(intent) ?: activity.packageName
            val dataDir = GuestIntent.dataDir(intent).orEmpty()
            val libDir = GuestIntent.libDir(intent).orEmpty()
            GuestContext.wrap(activity, apk, pkg, dataDir, libDir)
            GuestApplications.attachTo(activity, apk, pkg, dataDir, libDir)
        }

        super.callActivityOnCreate(activity, icicle)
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
