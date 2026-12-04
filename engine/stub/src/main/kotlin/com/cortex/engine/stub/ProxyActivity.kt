package com.cortex.engine.stub

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.cortex.engine.core.ProxyBridge

/**
 * Host for a guest activity inside slot N.
 *
 * Intentionally empty: the class exists so the manifest can declare one
 * component per slot, and every lifecycle event is routed through
 * [ProxyBridge]. Do not add logic here — it would be duplicated four times.
 */
abstract class ProxyActivity : Activity() {
    open val slotId: Int
        get() = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ProxyBridge.onActivityCreate(this, intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        ProxyBridge.onActivityNewIntent(this, intent)
    }

    class P0 : ProxyActivity() { override val slotId get() = 0 }
    class P0_L : ProxyActivity() { override val slotId get() = 0 }
    class P1 : ProxyActivity() { override val slotId get() = 1 }
    class P1_L : ProxyActivity() { override val slotId get() = 1 }
    class P2 : ProxyActivity() { override val slotId get() = 2 }
    class P2_L : ProxyActivity() { override val slotId get() = 2 }
    class P3 : ProxyActivity() { override val slotId get() = 3 }
    class P3_L : ProxyActivity() { override val slotId get() = 3 }
}

/** Translucent host used when the guest activity is a dialog/theme override. */
abstract class TransparentProxyActivity : ProxyActivity() {
    class P0 : TransparentProxyActivity() { override val slotId get() = 0 }
    class P1 : TransparentProxyActivity() { override val slotId get() = 1 }
    class P2 : TransparentProxyActivity() { override val slotId get() = 2 }
    class P3 : TransparentProxyActivity() { override val slotId get() = 3 }
}

/** Finishes immediately and forwards the real launch to the slot process. */
abstract class ProxyPendingActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        finish()
    }

    class P0 : ProxyPendingActivity()
    class P1 : ProxyPendingActivity()
    class P2 : ProxyPendingActivity()
    class P3 : ProxyPendingActivity()
}
