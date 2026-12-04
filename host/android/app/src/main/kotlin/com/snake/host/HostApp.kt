package com.snake.host

import android.app.Application
import android.util.Log
import com.snake.engine.core.Engine

/**
 * The host is a normal Application: it installs the engine and then lets the
 * engine decide, per process, whether it is the server, the UI, or a guest slot.
 */
class HostApp : Application() {

    private val TAG = "Snake.HostApp"

    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(base)
        Engine.install(base)
    }

    override fun onCreate() {
        super.onCreate()
        if (Engine.role == com.snake.engine.api.EngineRole.SERVER) {
            // Android 12+ bans starting a service from the background. The slot
            // provider can wake this process at any time, so a failure here must
            // not take the engine down — the daemon is retried from the UI.
            runCatching { com.snake.engine.stub.DaemonService.start(this) }
                .onFailure { Log.w(TAG, "daemon deferred: ${it.javaClass.simpleName}") }
        }
    }
}
