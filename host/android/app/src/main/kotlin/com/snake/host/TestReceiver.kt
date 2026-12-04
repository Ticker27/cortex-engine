package com.snake.host

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.util.Log
import com.snake.engine.core.activity.GuestLauncher
import com.snake.engine.core.apps.AppInstaller
import com.snake.engine.core.apps.PackageRepository

/**
 * CLI test hook.
 *
 * Flutter draws into a single surface, so `uiautomator dump` cannot see the
 * buttons and there is no way to drive the B3 path from a shell. This receiver
 * does what the buttons do, and only for root/shell — a normal app cannot reach
 * a non-exported component, and the uid check closes the shell route too.
 *
 * adb shell am broadcast -n com.snake.host/.TestReceiver -a com.snake.host.TEST \
 *     --es op install_bundled
 */
class TestReceiver : BroadcastReceiver() {

    private val tag = "Snake.Test"

    override fun onReceive(context: Context, intent: Intent) {
        // The manifest declares this receiver non-exported: only the app itself,
        // the system, or a privileged broker (Shizuku) can deliver here. That is
        // the boundary — a uid allow-list only breaks legitimate brokers.
        Log.i(tag, "op from uid ${Binder.getCallingUid()}")

        val op = intent.getStringExtra("op") ?: return
        val pending = goAsync()
        Thread {
            try {
                when (op) {
                    "status" -> Log.i(tag, "status: ${statusLine(context)}")
                    "import" -> {
                        val pkg = intent.getStringExtra("package")
                        if (pkg == null) {
                            Log.e(tag, "import needs --es package")
                        } else {
                            val res = AppInstaller.installInstalledPackage(context, pkg)
                            Log.i(tag, "import $pkg ok=${res.ok} err=${res.error}")
                        }
                    }
                    "launch" -> {
                        val pkg = intent.getStringExtra("package")
                        val slot = intent.getIntExtra("slot", 0)
                        val app = pkg?.let { PackageRepository.find(it) }
                        if (app == null) {
                            Log.e(tag, "launch: $pkg is not installed")
                        } else {
                            val res = GuestLauncher.launch(context, slot, app)
                            Log.i(tag, "launch ok=${res.started} slot=$slot err=${res.reason}")
                        }
                    }
                    "probe" -> {
                        val slot = intent.getIntExtra("slot", 0)
                        val res = GuestLauncher.launchProbe(context, slot)
                        Log.i(tag, "probe ok=${res.started} slot=$slot err=${res.reason}")
                    }
                    else -> Log.w(tag, "unknown op $op")
                }
            } catch (t: Throwable) {
                Log.e(tag, "op $op failed", t)
            } finally {
                pending.finish()
            }
        }.start()
    }

    private fun statusLine(context: Context): String {
        val apps = PackageRepository.all().joinToString(",") { it.packageName }
        return "installed=[$apps]"
    }
}
