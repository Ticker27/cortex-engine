package com.cortex.engine.core

import android.os.Parcel
import android.os.Parcelable
import com.cortex.engine.api.EngineContract
import com.cortex.engine.api.IClientConfig

/**
 * Portable form of [IClientConfig]. Field order is part of the wire contract —
 * append only, and bump [EngineContract.VERSION] when you do.
 */
class ClientConfig(
    override val packageName: String,
    override val processName: String,
    override val slotId: Int,
    override val userId: Int,
    override val appId: Int,
    override val flags: Int,
    override val dataDir: String,
    override val sourceDir: String,
    override val nativeLibDir: String,
    val guestApkPath: String,
    override val guestDataDir: String,
    override val slotToken: Long,
    override val contractVersion: Int = EngineContract.VERSION,
) : IClientConfig, Parcelable {

    constructor(parcel: Parcel) : this(
        packageName = parcel.readString().orEmpty(),
        processName = parcel.readString().orEmpty(),
        slotId = parcel.readInt(),
        userId = parcel.readInt(),
        appId = parcel.readInt(),
        flags = parcel.readInt(),
        dataDir = parcel.readString().orEmpty(),
        sourceDir = parcel.readString().orEmpty(),
        nativeLibDir = parcel.readString().orEmpty(),
        guestApkPath = parcel.readString().orEmpty(),
        guestDataDir = parcel.readString().orEmpty(),
        slotToken = parcel.readLong(),
        contractVersion = parcel.readInt(),
    )

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeString(packageName)
        dest.writeString(processName)
        dest.writeInt(slotId)
        dest.writeInt(userId)
        dest.writeInt(appId)
        dest.writeInt(flags)
        dest.writeString(dataDir)
        dest.writeString(sourceDir)
        dest.writeString(nativeLibDir)
        dest.writeString(guestApkPath)
        dest.writeString(guestDataDir)
        dest.writeLong(slotToken)
        dest.writeInt(contractVersion)
    }

    override fun describeContents(): Int = 0

    fun isValid(): Boolean = contractVersion == EngineContract.VERSION && packageName.isNotEmpty()

    override fun toString(): String =
        "ClientConfig(pkg=$packageName, process=$processName, slot=$slotId, user=$userId, " +
            "guestData=$guestDataDir, token=..)"

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<ClientConfig> = object : Parcelable.Creator<ClientConfig> {
            override fun createFromParcel(parcel: Parcel): ClientConfig = ClientConfig(parcel)
            override fun newArray(size: Int): Array<ClientConfig?> = arrayOfNulls(size)
        }
    }
}
