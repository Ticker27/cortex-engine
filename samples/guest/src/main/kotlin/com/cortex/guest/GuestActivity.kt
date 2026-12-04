package com.cortex.guest

import android.app.Activity
import android.os.Bundle
import android.os.Process
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Minimal guest payload.
 *
 * No resources, no dependencies, no theme overrides: everything it needs comes
 * from the boot class loader, so the only thing the engine has to get right is
 * the class loader and the activity instance.
 */
class GuestActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val padding = (24 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
        }

        val lines = listOf(
            "Cortex guest app",
            "",
            "package: $packageName",
            "filesDir: ${filesDir.absolutePath}",
            "write test: ${writeMarker()}",
            "pid: ${Process.myPid()}",
            "class loader: ${javaClass.classLoader}",
            "task: $taskId",
            "extras: ${intent?.extras?.keySet()?.joinToString() ?: "-"}",
        )

        lines.forEachIndexed { index, line ->
            root.addView(TextView(this).apply {
                text = line
                textSize = if (index == 0) 22f else 14f
                if (index == 0) setTypeface(null, android.graphics.Typeface.BOLD)
                val gap = (6 * resources.displayMetrics.density).toInt()
                setPadding(0, gap, 0, gap)
            })
        }

        setContentView(root)
    }

    /** Proves the IO policy: the guest path must land under the engine's root tree. */
    private fun writeMarker(): String = runCatching {
        val marker = java.io.File(filesDir, "hello.txt")
        marker.parentFile?.mkdirs()
        marker.writeText("cortex " + android.os.Process.myPid())
        "ok (${marker.length()}B)"
    }.getOrElse { "failed: ${it.javaClass.simpleName}" }
}
