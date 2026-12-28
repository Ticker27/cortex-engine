package com.cortex.engine.stub

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.cortex.engine.core.Engine
import com.cortex.engine.core.client.SlotManagerBinder

/**
 * Binds the slot control plane into the `:engine` process.
 *
 * The service is a thin holder: the authority is [SlotManagerBinder], which
 * answers acquire/release/stop/list against the engine process's slot pool.
 * Processes that need the pool — the host before a launch, a slot when its
 * guest activity is destroyed — bind here instead of keeping their own copy
 * of the allocator.
 */
class EngineControlService : Service() {

    override fun onBind(intent: Intent?): IBinder = SlotManagerBinder(Engine.slots)
}
