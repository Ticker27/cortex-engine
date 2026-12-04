package com.snake.engine.core.activity

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Process
import android.util.TypedValue
import android.widget.LinearLayout
import android.widget.TextView
import com.snake.engine.core.Engine
import com.snake.engine.core.ProxyBridge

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
            "pid: ${Process.myPid()}",
            "instrumentation: ${ActivityThreadPatcher.isInstalled()}",
            "io rules: ${Engine.io.size()}",
            "target: ${intent?.getStringExtra(GuestIntent.EXTRA_GUEST_CLASS) ?: "-"}",
        )

        val padding = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, 24f, resources.displayMetrics
        ).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
        }

        lines.forEachIndexed { index, line ->
            root.addView(TextView(this).apply {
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
        const val NAME = "com.snake.engine.core.activity.ProbeGuestActivity"
    }
}

/**
 * Builds the intent that wakes a slot process and hands it a guest activity.
 *
 * The stub class name is a string on purpose: `:engine:core` must not depend on
 * `:engine:stub`, which already depends on core.
 */
object GuestLauncher {

    private const val STUB_PACKAGE = "com.snake.engine.stub"

    fun stubClassFor(slotId: Int): String = "$STUB_PACKAGE.ProxyActivity\$P$slotId"

    /**
     * @return the intent that was started, or null when the launch was refused.
     */
    fun launch(
        context: Context,
        slotId: Int,
        guestClass: String,
        guestPackage: String,
    ): Intent? {
        val intent = Intent().apply {
            setClassName(context.packageName, stubClassFor(slotId))
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            GuestIntent.with(this, guestClass, guestPackage)
            putExtra(ProxyBridge.EXTRA_SLOT_ID, slotId)
        }
        return try {
            context.startActivity(intent)
            intent
        } catch (t: Throwable) {
            android.util.Log.e("Snake.Launcher", "launch failed", t)
            null
        }
    }

    /** B2 path: prove the hook with the built-in probe activity. */
    fun launchProbe(context: Context, slotId: Int = 0): Intent? =
        launch(context, slotId, ProbeGuestActivity.NAME, context.packageName)
}
