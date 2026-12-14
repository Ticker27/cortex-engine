package com.cortex.engine.core.activity

import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Handler
import android.os.Message
import com.cortex.engine.api.EngineContract
import com.cortex.engine.core.EngineLog
import com.cortex.engine.core.Native
import java.lang.reflect.Field

/**
 * Rewrites the launch record that ActivityThread is about to execute.
 *
 * The instrumentation hook decides *which* object is instantiated, but the
 * framework still attaches it with the stub's ActivityInfo: component name,
 * package, applicationInfo and theme would all point at the host. Apps read
 * those (analytics, task affinity, `getComponentName()`), so the record has to
 * carry the guest values before the activity is created.
 *
 * Both shapes are handled:
 *  - API 28+: EXECUTE_TRANSACTION -> ClientTransaction -> LaunchActivityItem
 *  - legacy: LAUNCH_ACTIVITY -> ActivityClientRecord
 *
 * The record is copied, never mutated in place: ActivityInfo/ApplicationInfo
 * can be shared with the host LoadedApk and mutating them corrupts the host.
 */
object LaunchRecordPatch {

    private const val TAG = "Cortex.Launch"
    private val INTENT = arrayOf("Landroid/content/Intent;")
    private val ACTIVITY_INFO = arrayOf("Landroid/content/pm/ActivityInfo;")
    private val LIST = arrayOf("Ljava/util/List;", "Ljava/util/ArrayList;")

    @Volatile
    private var installed = false

    fun isInstalled(): Boolean = installed

    fun install(thread: Any): Boolean {
        if (installed) return true
        synchronized(this) {
            if (installed) return true
            return try {
                val handler = (
                    com.cortex.engine.core.Native.getField(
                        thread,
                        "mH",
                        arrayOf("Landroid/os/Handler;", "Landroid/app/ActivityThread\$H;"),
                    ) ?: field(thread, "mH")
                    ) as? Handler ?: return fail("ActivityThread.mH not found")
                val callbackField = Handler::class.java.getDeclaredField("mCallback")
                callbackField.isAccessible = true
                val previous = callbackField.get(handler) as? Handler.Callback
                val callback = object : Handler.Callback {
                    override fun handleMessage(msg: Message): Boolean {
                        runCatching { patch(msg) }
                            .onFailure { EngineLog.w(TAG, "patch failed: ${it.message}") }
                        return previous?.handleMessage(msg) ?: false
                    }
                }
                callbackField.set(handler, callback)
                installed = true
                EngineLog.i(TAG, "launch-record hook installed")
                true
            } catch (t: Throwable) {
                fail("install failed: ${t.javaClass.simpleName}: ${t.message}")
            }
        }
    }

    private val seenShapes = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    private fun patch(msg: Message) {
        val obj = msg.obj ?: return
        when {
            obj.javaClass.name.endsWith("ActivityClientRecord") -> {
                val intent = get(obj, "intent", INTENT) as? Intent ?: return
                val info = get(obj, "activityInfo", ACTIVITY_INFO) as? ActivityInfo ?: return
                val copy = rewrite(intent, info) ?: return
                set(obj, "activityInfo", ACTIVITY_INFO, copy)
            }

            obj.javaClass.name.contains("ClientTransaction") -> {
                val callbacks = get(obj, "mActivityCallbacks", LIST) as? List<*> ?: return
                for (item in callbacks) {
                    if (item == null) continue
                    if (!item.javaClass.name.endsWith("LaunchActivityItem")) {
                        note("callback " + item.javaClass.name)
                        continue
                    }
                    val intent = get(item, "mIntent", INTENT) as? Intent ?: continue
                    val info = get(item, "mInfo", ACTIVITY_INFO) as? ActivityInfo ?: continue
                    val copy = rewrite(intent, info) ?: continue
                    set(item, "mInfo", ACTIVITY_INFO, copy)
                }
            }

            else -> note(msg.what.toString() + " " + obj.javaClass.name)
        }
    }

    private fun note(shape: String) {
        if (seenShapes.add(shape)) EngineLog.d(TAG, "message shape: $shape")
    }

    private fun get(target: Any, name: String, signatures: Array<String>): Any? =
        Native.getField(target, name, signatures) ?: field(target, name)?.get(target)

    private fun set(target: Any, name: String, signatures: Array<String>, value: Any) {
        if (Native.setField(target, name, signatures, value)) return
        field(target, name)?.set(target, value)
    }

    /** @return a rewritten copy, or null when this is not a guest launch. */
    private fun rewrite(intent: Intent, info: ActivityInfo): ActivityInfo? {
        val guestClass = intent.getStringExtra(EngineContract.EXTRA_GUEST_CLASS) ?: return null
        val guestPkg = intent.getStringExtra(EngineContract.EXTRA_GUEST_PACKAGE) ?: return null
        val apk = intent.getStringExtra(EngineContract.EXTRA_GUEST_APK)
        val data = intent.getStringExtra(EngineContract.EXTRA_GUEST_DATA)
        val lib = intent.getStringExtra(EngineContract.EXTRA_GUEST_LIB)

        // Do NOT touch applicationInfo: ActivityThread calls
        // LoadedApk.makeApplicationInner() with this ActivityInfo, and a guest
        // package there makes it instantiate the host application class from the
        // guest APK (ClassNotFoundException -> slot restart loop, seen on API 36).
        // The host LoadedApk must stay in place; the guest Application is created
        // by GuestApplications and installed into the activity afterwards.
        val copy = ActivityInfo(info)
        copy.packageName = guestPkg
        copy.name = guestClass
        intent.component = ComponentName(guestPkg, guestClass)
        if (apk == null || data == null) {
            EngineLog.w(TAG, "launch extras incomplete (apk=$apk data=$data)")
        }
        if (lib == null) EngineLog.d(TAG, "no lib dir in launch extras (${copy.packageName})")
        EngineLog.i(TAG, "launch record rewritten -> $guestPkg/$guestClass")
        return copy
    }

    private fun field(target: Any, name: String): Field? =
        runCatching {
            var type: Class<*>? = target.javaClass
            while (type != null) {
                try {
                    return type.getDeclaredField(name).apply { isAccessible = true }
                } catch (_: NoSuchFieldException) {
                    type = type.superclass
                }
            }
            null
        }.getOrNull()

    private fun fail(reason: String): Boolean {
        EngineLog.w(TAG, reason)
        return false
    }
}
