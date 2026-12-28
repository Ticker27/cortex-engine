package com.cortex.engine.core.activity

import android.content.Intent
import com.cortex.engine.api.EngineContract

/**
 * Helpers for reading the guest-class information out of the intent that
 * launches a guest Activity.
 *
 * The launch intent carries the guest Activity class name in
 * [EngineContract.EXTRA_GUEST_CLASS]. The stub ProxyActivity reads this to
 * determine which guest Activity to create; the EngineInstrumentation uses it
 * to decide whether to create a guest Activity or to let the stub finish
 * itself.
 */
object GuestIntent {

    /**
     * Read the guest Activity class name from [intent], or null when the
     * intent was not a guest launch.
     */
    fun guestClass(intent: Intent?): String? {
        if (intent == null) return null
        return intent.getStringExtra(EngineContract.EXTRA_GUEST_CLASS)
    }

    /**
     * Read the guest package name from [intent], or null when absent.
     */
    fun guestPackage(intent: Intent?): String? {
        if (intent == null) return null
        return intent.getStringExtra(EngineContract.EXTRA_GUEST_PACKAGE)
    }

    /**
     * Read the slot id from [intent], or -1 when absent.
     */
    fun slotId(intent: Intent?): Int {
        if (intent == null) return -1
        return intent.getIntExtra(EngineContract.EXTRA_SLOT_ID, -1)
    }

    /**
     * Read the slot token from [intent], or 0 when absent.
     */
    fun slotToken(intent: Intent?): Long {
        if (intent == null) return 0L
        return intent.getLongExtra(EngineContract.EXTRA_SLOT_TOKEN, 0L)
    }
}
