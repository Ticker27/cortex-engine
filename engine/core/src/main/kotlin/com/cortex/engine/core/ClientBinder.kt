package com.cortex.engine.core

import android.os.Binder
import android.os.Parcel

/**
 * What the server receives back from an attached client process.
 *
 * It is a plain Binder (not AIDL): the client answers on `onTransact` so the
 * server can ask for slot state without a round-trip through the framework.
 * The server stores this binder in its service registry so it can query the
 * client directly after attach.
 */
class ClientBinder(val config: ClientConfig) : Binder() {

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean = when (code) {
        CODE_DESCRIBE -> {
            reply?.writeInt(config.slotId)
            reply?.writeString(config.packageName)
            reply?.writeString(config.processName)
            reply?.writeInt(config.userId)
            true
        }
        CODE_PING -> {
            reply?.writeInt(android.os.Process.myPid())
            true
        }
        else -> super.onTransact(code, data, reply, flags)
    }

    override fun toString(): String = "ClientBinder(${config.packageName}@${config.slotId})"

    companion object {
        const val CODE_PING = Binder.FIRST_CALL_TRANSACTION
        const val CODE_DESCRIBE = Binder.FIRST_CALL_TRANSACTION + 1
        const val DESCRIPTOR = "com.cortex.engine.CLIENT"
    }
}
