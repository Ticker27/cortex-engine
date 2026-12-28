package com.cortex.engine.core.activity

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import com.cortex.engine.core.EngineLog
import com.cortex.engine.api.EngineContract
import com.cortex.engine.core.ClientConfig
import com.cortex.engine.core.Engine
import com.cortex.engine.core.EngineBundles
import com.cortex.engine.core.apps.GuestClassLoaders
import com.cortex.engine.core.apps.InstalledApp

/**
 * Stand-in for a guest activity during B2.
 *
 * It is deliberately **not** declared in the manifest: the only way it can run
 * is through [EngineInstrumentation.newActivity], which proves that the hook —
 * not the framework — decided what got launched.
 */
class ProbeGuestActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val config = Engine.clientConfig
        val lines = listOf(
            "guest probe running",
            "",
            "package: ${config?.packageName ?: "(unattached)"}",
            "slot: ${config?.slotId ?: -1}",
            "uid: ${config?.userId ?: -1}",
            "process: ${Engine.processName}",
            "pid: ${android.os.Process.myPid()}",
            "instrumentation: ${ActivityThreadPatcher.isInstalled()}",
            "io rules: ${Engine.io.size()}",
            "target: ${intent?.getStringExtra(GuestIntent.EXTRA_GUEST_CLASS) ?: "-"}",
        )

        val padding = (24 * resources.displayMetrics.density).toInt()
        val root = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
        }
        lines.forEachIndexed { index, line ->
            root.addView(android.widget.TextView(this).apply {
                text = line
                textSize = if (index == 0) 20f else 14f
                if (index == 0) setTypeface(null, android.graphics.Typeface.BOLD)
                val gap = (6 * resources.displayMetrics.density).toInt()
                setPadding(0, gap, 0, gap)
            })
        }
        setContentView(root)
    }

    companion object {
        const val NAME = "com.cortex.engine.core.activity.ProbeGuestActivity"
    }
}

/** Convenience: the probe needs no installed app. */
object GuestIntent {

    const val EXTRA_GUEST_CLASS = EngineContract.EXTRA_GUEST_CLASS
    const val EXTRA_GUEST_PACKAGE = EngineContract.EXTRA_GUEST_PACKAGE
    const val EXTRA_GUEST_APK = EngineContract.EXTRA_GUEST_APK
    const val EXTRA_GUEST_DATA = EngineContract.EXTRA_GUEST_DATA
    const val EXTRA_GUEST_LIB = EngineContract.EXTRA_GUEST_LIB

    fun guestClass(intent: Intent?): String? = intent?.getStringExtra(EXTRA_GUEST_CLASS)

    fun apkPath(intent: Intent?): String? = intent?.getStringExtra(EXTRA_GUEST_APK)

    fun guestPackage(intent: Intent?): String? = intent?.getStringExtra(EXTRA_GUEST_PACKAGE)

    fun dataDir(intent: Intent?): String? = intent?.getStringExtra(EXTRA_GUEST_DATA)

    fun libDir(intent: Intent?): String? = intent?.getStringExtra(EXTRA_GUEST_LIB)

    fun with(base: Intent, guestClass: String, guestPackage: String): Intent = base.apply {
        putExtra(EXTRA_GUEST_CLASS, guestClass)
        putExtra(EXTRA_GUEST_PACKAGE, guestPackage)
    }
}

/** Instantiates activity classes from the right class loader. */
object GuestActivityFactory {

    fun create(className: String, classLoader: ClassLoader): Activity {
        val type = Class.forName(className, true, classLoader)
        require(Activity::class.java.isAssignableFrom(type)) { "$className is not an Activity" }
        return type.getDeclaredConstructor().newInstance() as Activity
    }

    /** Guest APK loader when the intent carries one, otherwise fall back. */
    fun loaderFor(intent: Intent?, fallback: ClassLoader): ClassLoader {
        val apk = GuestIntent.apkPath(intent) ?: return fallback
        return GuestClassLoaders.loaderFor(
            context = null,
            apkPath = apk,
            dataDir = GuestIntent.dataDir(intent).orEmpty(),
            libDir = GuestIntent.libDir(intent).orEmpty(),
        )
    }
}

/**
 * Wakes a slot process and hands it a guest activity.
 *
 * Order matters: the provider call is what spawns the process and delivers the
 * [ClientConfig]; starting the activity before that would launch the stub into a
 * process that has not attached yet.
 */
object GuestLauncher {

    private const val TAG = "Cortex.Launcher"
    private const val STUB_PACKAGE = "com.cortex.engine.stub"

    data class LaunchResult(
        val started: Boolean,
        val reason: String? = null,
        /** Bearer token minted by acquire; the caller must present it to stop. */
        val token: Long = 0L,
    )

    fun stubClassFor(slotId: Int): String = "$STUB_PACKAGE.ProxyActivity\$P$slotId"

    fun authorityFor(context: Context, slotId: Int): String =
        EngineContract.proxyAuthority(context.packageName, slotId)

    /** Launches the app's first declared activity. */
    fun launch(context: Context, slotId: Int, app: InstalledApp): LaunchResult {
        val activity = app.launchActivity
            ?: return LaunchResult(false, "no activity declared in ${app.packageName}")
        return launch(context, slotId, app, activity)
    }

    fun launch(context: Context, slotId: Int, app: InstalledApp, activityClass: String): LaunchResult {
        // B5b: the engine's slot manager is the single authority — never
        // launch into a slot that was not acquired through it.
        val acquired = when (val outcome =
            com.cortex.engine.core.client.SlotManagerClient.acquire(context, app.packageName, slotId)) {
            is com.cortex.engine.core.client.AcquireOutcome.Acquired -> outcome
            com.cortex.engine.core.client.AcquireOutcome.Busy ->
                return LaunchResult(false, "slot $slotId busy (${app.packageName})")
            com.cortex.engine.core.client.AcquireOutcome.Invalid ->
                return LaunchResult(false, "slot manager unreachable")
        }
        val slot = acquired.slot
        val token = acquired.token
        val slotId = slot.id

        if (!attach(context, slotId, app, token)) {
            com.cortex.engine.core.client.SlotManagerClient.release(context, slotId, token)
            return LaunchResult(false, "attach failed for ${app.packageName}")
        }

        val intent = Intent().apply {
            setClassName(context.packageName, stubClassFor(slotId))
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EngineContract.EXTRA_SLOT_ID, slotId)
            putExtra(GuestIntent.EXTRA_GUEST_CLASS, activityClass)
            putExtra(GuestIntent.EXTRA_GUEST_PACKAGE, app.packageName)
            putExtra(GuestIntent.EXTRA_GUEST_APK, app.apkPath)
            putExtra(GuestIntent.EXTRA_GUEST_DATA, app.guestDataDir)
            putExtra(GuestIntent.EXTRA_GUEST_LIB, app.libDir)
        }

        return try {
            context.startActivity(intent)
            LaunchResult(true, token = token)
        } catch (t: Throwable) {
            EngineLog.e(TAG, "startActivity failed", t)
            com.cortex.engine.core.client.SlotManagerClient.release(context, slotId, token)
            LaunchResult(false, t.message)
        }
    }

    /**
     * Delivers the client config through the slot provider.
     *
     * A ContentProvider call creates the process if it is not alive, which is the
     * only way to hand over state before the first activity exists.
     */
    fun attach(context: Context, slotId: Int, app: InstalledApp, slotToken: Long): Boolean {
        val config = ClientConfig(
            packageName = app.packageName,
            processName = ":p$slotId",
            slotId = slotId,
            userId = app.userId,
            appId = app.appId,
            flags = 0,
            dataDir = app.dataDir,
            sourceDir = app.apkPath,
            nativeLibDir = app.libDir,
            guestApkPath = app.guestApkPath,
            guestDataDir = app.guestDataDir,
            slotToken = slotToken,
        )

        val bundle = EngineBundles.bundleOf(EngineContract.KEY_CLIENT_CONFIG to config)
        val uri = Uri.parse("content://${authorityFor(context, slotId)}")

        return try {
            val reply = context.contentResolver.call(uri, EngineContract.METHOD_ATTACH, null, bundle)
            val code = reply?.getInt(EngineContract.KEY_RESULT_CODE, -1) ?: -1
            EngineLog.i(TAG, "attach slot $slotId -> code=$code")
            code == EngineContract.RESULT_OK
        } catch (t: Throwable) {
            EngineLog.e(TAG, "attach threw", t)
            false
        }
    }

    /** B2 path: prove the hook with the built-in probe activity. */
    fun launchProbe(context: Context, slotId: Int = 0): LaunchResult {
        val probe = InstalledApp(
            packageName = context.packageName,
            label = "probe",
            versionCode = 0,
            versionName = "0",
            apkPath = "",
            dataDir = context.filesDir.absolutePath,
            libDir = context.applicationInfo.nativeLibraryDir,
            activities = listOf(ProbeGuestActivity.NAME),
        )

        // The probe occupies a slot like any other guest: the control plane
        // stays the single authority even on the diagnostic path.
        val acquired = when (val outcome =
            com.cortex.engine.core.client.SlotManagerClient.acquire(context, probe.packageName, slotId)) {
            is com.cortex.engine.core.client.AcquireOutcome.Acquired -> outcome
            com.cortex.engine.core.client.AcquireOutcome.Busy ->
                return LaunchResult(false, "slot $slotId busy (probe)")
            com.cortex.engine.core.client.AcquireOutcome.Invalid ->
                return LaunchResult(false, "slot manager unreachable")
        }
        val slot = acquired.slot
        val token = acquired.token
        val slotId = slot.id

        val intent = Intent().apply {
            setClassName(context.packageName, stubClassFor(slotId))
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EngineContract.EXTRA_SLOT_ID, slotId)
            putExtra(GuestIntent.EXTRA_GUEST_CLASS, ProbeGuestActivity.NAME)
            putExtra(GuestIntent.EXTRA_GUEST_PACKAGE, context.packageName)
        }
        return try {
            context.startActivity(intent)
            LaunchResult(true, token = token)
        } catch (t: Throwable) {
            com.cortex.engine.core.client.SlotManagerClient.release(context, slotId, token)
            LaunchResult(false, t.message)
        }
    }
}
