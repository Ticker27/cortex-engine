package com.cortex.engine.stub

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.cortex.engine.core.ProxyBridge

/** Receives guest broadcasts inside the engine process and forwards them. */
class ProxyBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        try {
            intent.setExtrasClassLoader(context.classLoader)
            ProxyBridge.onBroadcastReceive(context, intent, pending)
        } catch (t: Throwable) {
            pending.finish()
            throw t
        }
    }
}
