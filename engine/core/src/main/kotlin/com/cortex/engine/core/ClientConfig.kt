package com.cortex.engine.core

import android.os.Parcel
import android.os.Parcelable
import com.cortex.engine.api.IClientConfig

/**
 * The payload the server hands to a freshly spawned client process at attach
 * time. Implements [IClientConfig] and is serialized via [EngineBundles] in
 * the documented field order.
 *
 * Every field is set by the server before the attach; the client never
 * modifies it. A client that reads a stale or missing field must refuse the
 * handshake rather than guess.
 */
data class ClientConfig(
    override val contractVersion: Int,
    override val packageName: String,
    override val processName: String,
    override val slotId: Int,
    override val userId: Int,
    override val appId: Int,
    override val flags: Int,
    override val dataDir: String,
    override val sourceDir: String,
    override val nativeLibDir: String,
    override val guestDataDir: String,
    override val slotToken: Long,
) : IClientConfig, Parcelable {

    constructor(parcel: Parcel) : this(
        contractVersion = parcel.readInt(),
        packageName = parcel.readString() ?: "",
        processName = parcel.readString() ?: "",
        slotId = parcel.readInt(),
        userId = parcel.readInt(),
        appId = parcel.readInt(),
        flags = parcel.readInt(),
        dataDir = parcel.readString() ?: "",
        sourceDir = parcel.readString() ?: "",
        nativeLibDir = parcel.readString() ?: "",
        guestDataDir = parcel.readString() ?: "",
        slotToken = parcel.readLong(),
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeInt(contractVersion)
        parcel.writeString(packageName)
        parcel.writeString(processName)
        parcel.writeInt(slotId)
        parcel.writeInt(userId)
        parcel.writeInt(appId)
        parcel.writeInt(flags)
        parcel.writeString(dataDir)
        parcel.writeString(sourceDir)
        parcel.writeString(nativeLibDir)
        parcel.writeString(guestDataDir)
        parcel.writeLong(slotToken)
    }

    override fun describeContents(): Int = 0

    /**
     * Serialize the config to a byte array, for transport through a channel
     * that only accepts strings (e.g. content provider `call()` pre-API-33).
     * The byte layout is the same as the Parcel field order.
     */
    fun toBytes(): ByteArray {
        val parcel = android.os.Parcel.obtain()
        try {
            parcel.writeInt(contractVersion)
            parcel.writeString(packageName)
            parcel.writeString(processName)
            parcel.writeInt(slotId)
            parcel.writeInt(userId)
            parcel.writeInt(appId)
            parcel.writeInt(flags)
            parcel.writeString(dataDir)
            parcel.writeString(sourceDir)
            parcel.writeString(nativeLibDir)
            parcel.writeString(guestDataDir)
            parcel.writeLong(slotToken)
            return parcel.marshall()
        } finally {
            parcel.recycle()
        }
    }

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<ClientConfig> = object : Parcelable.Creator<ClientConfig> {
            override fun createFromParcel(parcel: Parcel): ClientConfig = ClientConfig(parcel)
            override fun newArray(size: Int): Array<ClientConfig?> = arrayOfNulls(size)
        }

        /**
         * Build a config for a freshly acquired slot. The server calls this
         * after `SlotAllocator.acquire()` succeeds.
         */
        fun forSlot(
            packageName: String,
            processName: String,
            slotId: Int,
            userId: Int,
            appId: Int,
            dataDir: String,
            sourceDir: String,
            nativeLibDir: String,
            guestDataDir: String,
            slotToken: Long,
        ): ClientConfig = ClientConfig(
            contractVersion = com.cortex.engine.api.EngineContract.VERSION,
            packageName = packageName,
            processName = processName,
            slotId = slotId,
            userId = userId,
            appId = appId,
            flags = 0,
            dataDir = dataDir,
            sourceDir = sourceDir,
            nativeLibDir = nativeLibDir,
            guestDataDir = guestDataDir,
            slotToken = slotToken,
        )
    }
}
