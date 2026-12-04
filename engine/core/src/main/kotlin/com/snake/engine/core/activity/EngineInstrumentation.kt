package com.snake.engine.core.activity

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import java.lang.reflect.Field

/**
 * Instrumentation that swaps a stub activity for the guest one.
 *
 * ActivityThread asks the Instrumentation for the instance it should launch, so
 * returning a different object here means the manifest declaration
 * (`ProxyActivity$P0`) never runs its own onCreate — the guest class does, with
 * the guest class loader, still inside the slot process the framework already
 * spawned.
 */
class EngineInstrumentation : Instrumentation() {

    private val tag = "Snake.Instr"

    override fun onCreate(arguments: Bundle?) {
        // Called by ActivityThread only for the process-wide instance; ours is
        // installed afterwards, so this must not reset thread state.
    }

    override fun newActivity(cl: ClassLoader?, className: String?, intent: Intent?): Activity {
        val guest = GuestIntent.guestClass(intent)
        if (guest != null) {
            val activity = GuestActivityFactory.create(guest, cl ?: javaClass.classLoader)
            Log.i(tag, "guest activity instantiated: $guest -> ${activity.javaClass.name}")
            return activity
        }
        // No guest payload: behave like a normal launch of the stub.
        val name = className ?: intent?.component?.className
        ?: error("newActivity without a class name")
        return super.newActivity(cl, name, intent)
    }

    override fun callActivityOnCreate(activity: Activity, icicle: Bundle?) {
        Log.d(tag, "create ${activity.javaClass.name}")
        super.callActivityOnCreate(activity, icicle)
    }

    /**
     * Copy the state the framework expects an Instrumentation to hold.
     *
     * A fresh Instrumentation has a null thread and context; leaving them null
     * makes every later call (`startActivity`, `execStartActivity`) throw.
     */
    fun inheritFrom(base: Instrumentation) {
        copy(base, "mThread")
        copy(base, "mInstrContext")
        copy(base, "mAppContext")
        copy(base, "mComponent")
        copy(base, "mMessageQueue")
    }

    private fun copy(base: Instrumentation, field: String) {
        try {
            val f: Field = Instrumentation::class.java.getDeclaredField(field)
            f.isAccessible = true
            f.set(this, f.get(base))
        } catch (t: Throwable) {
            Log.w(tag, "cannot inherit $field", t)
        }
    }
}

/** Extras that describe the guest activity a stub should become. */
object GuestIntent {

    const val EXTRA_GUEST_CLASS = "engine.extra.guest_class"
    const val EXTRA_GUEST_PACKAGE = "engine.extra.guest_package"

    fun guestClass(intent: Intent?): String? =
        intent?.getStringExtra(EXTRA_GUEST_CLASS)

    fun with(base: Intent, guestClass: String, guestPackage: String): Intent =
        base.apply {
            putExtra(EXTRA_GUEST_CLASS, guestClass)
            putExtra(EXTRA_GUEST_PACKAGE, guestPackage)
        }
}

/** Instantiates guest activity classes. */
object GuestActivityFactory {

    /**
     * @param classLoader loader of the guest APK once B3 lands; the engine's own
     * loader during the B2 probe.
     */
    fun create(className: String, classLoader: ClassLoader): Activity {
        val type = Class.forName(className, true, classLoader)
        require(Activity::class.java.isAssignableFrom(type)) { "$className is not an Activity" }
        return type.getDeclaredConstructor().newInstance() as Activity
    }

    /** Convenience for the probe path. */
    fun contextOf(activity: Activity): Context = activity.applicationContext
}
