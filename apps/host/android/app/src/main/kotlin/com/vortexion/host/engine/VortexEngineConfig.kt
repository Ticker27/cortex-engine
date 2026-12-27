package com.vortexion.host.engine

import android.os.Parcel
import android.os.Parcelable

/**
 * Typed IPC config parcelable (Master Architecture §9.1).
 * Field order is the wire format: append fields, never reorder.
 */
data class VortexEngineConfig(
    val apiVersion: Int = VortexProtocol.API_VERSION,
    val maxSessions: Int = 16,
    val storageQuotaBytes: Long = 0L,
) : Parcelable {
    constructor(parcel: Parcel) : this(
        apiVersion = parcel.readInt(),
        maxSessions = parcel.readInt(),
        storageQuotaBytes = parcel.readLong(),
    )

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeInt(apiVersion)
        dest.writeInt(maxSessions)
        dest.writeLong(storageQuotaBytes)
    }

    override fun describeContents(): Int = 0

    companion object CREATOR : Parcelable.Creator<VortexEngineConfig> {
        override fun createFromParcel(parcel: Parcel): VortexEngineConfig =
            VortexEngineConfig(parcel)

        override fun newArray(size: Int): Array<VortexEngineConfig?> =
            arrayOfNulls(size)
    }
}
