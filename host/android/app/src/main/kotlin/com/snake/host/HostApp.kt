package com.snake.host

import android.app.Application
import com.snake.engine.core.Engine

/**
 * The host is a normal Application: it installs the engine and then lets the
 * engine decide, per process, whether it is the server, the UI, or a guest slot.
 */
class HostApp : Application() {
    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(base)
        Engine.install(base)
    }

    override fun onCreate() {
        super.onCreate()
        if (Engine.role == com.snake.engine.api.EngineRole.SERVER) {
            com.snake.engine.stub.DaemonService.start(this)
        }
    }
}
