package com.cortex.engine.core

import android.os.Bundle
import android.os.Parcel
import com.cortex.engine.api.EngineContract

/**
 * Helper for building and inspecting the bundles that cross the
 * server → client boundary.
 *
 * Every bundle carries [EngineContract.KEY_CONTRACT_VERSION]. A client that
 * receives a version it does not understand must refuse the handshake rather
 * than try to parse a payload it cannot fully read.
 */
object EngineBundles {

    /**
     * Write [value] as a `Parcelable` inside [extras] under [key]. Used for
     * values that cross the provider boundary as a single object (e.g.
     * [ClientConfig]).
     */
    fun putParcelable(extras: Bundle, key: String, value: Parcelable) {
        extras.putParcelable(key, value)
    }

    /** Read a `Parcelable` from [extras]; null when absent. */
    fun getParcelable(extras: Bundle?, key: String): Parcelable? =
        extras?.getParcelable(key)

    /**
     * Build a result bundle with [code] as the result code. No contract
     * version is included on error replies — the caller's version was already
     * checked during the handshake.
     */
    fun bundleOf(code: Int): Bundle {
        return Bundle().apply { putInt(EngineContract.KEY_RESULT_CODE, code) }
    }

    /**
     * Build a result bundle that also carries the contract version. Used on
     * the success path so the caller can confirm the reply matches what it
     * sent.
     */
    fun resultBundle(code: Int): Bundle {
        return Bundle().apply {
            putInt(EngineContract.KEY_RESULT_CODE, code)
            putInt(EngineContract.KEY_CONTRACT_VERSION, EngineContract.VERSION)
        }
    }

    /** True when [extras] carries a contract version this build understands. */
    fun isCompatible(extras: Bundle?): Boolean {
        if (extras == null) return false
        val version = extras.getInt(EngineContract.KEY_CONTRACT_VERSION, -1)
        return version == EngineContract.VERSION
    }

    /**
     * Serialize a `Parcelable` to a byte array. Used when the payload must
     * travel through a channel that does not carry typed objects (e.g. a
     * content provider `call()` that pre-API-33 only accepts strings).
     */
    fun parcelToBytes(parcelable: Parcelable): ByteArray {
        val parcel = Parcel.obtain()
        try {
            parcel.writeParcelable(parcelable, 0)
            return parcel.marshall()
        } finally {
            parcel.recycle()
        }
    }

    /** Deserialize a `Parcelable` from bytes produced by [parcelToBytes]. */
    @Suppress("UNCHECKED_CAST")
    fun parcelFromBytes(bytes: ByteArray, cls: Class<out Parcelable>): Parcelable? {
        val parcel = Parcel.obtain()
        try {
            parcel.unmarshall(bytes)
            parcel.setDataPosition(0)
            return parcel.readParcelable(cls.classLoader) as? Parcelable
        } finally {
            parcel.recycle()
        }
    }

    /** Write [value] to a `Parcel` in the documented field order. */
    fun writeClientConfig(parcel: Parcel, config: ClientConfig) {
        parcel.writeInt(EngineContract.VERSION)
        parcel.writeString(config.packageName)
        parcel.writeString(config.processName)
        parcel.writeInt(config.slotId)
        parcel.writeInt(config.userId)
        parcel.writeInt(config.appId)
        parcel.writeInt(config.flags)
        parcel.writeString(config.dataDir)
        parcel.writeString(config.sourceDir)
        parcel.writeString(config.nativeLibDir)
        parcel.writeString(config.guestDataDir)
        parcel.writeLong(config.slotToken)
    }

    /** Read a [ClientConfig] from [parcel] using the documented field order. */
    fun readClientConfig(parcel: Parcel): ClientConfig {
        val version = parcel.readInt()
        val packageName = parcel.readString() ?: ""
        val processName = parcel.readString() ?: ""
        val slotId = parcel.readInt()
        val userId = parcel.readInt()
        val appId = parcel.readInt()
        val flags = parcel.readInt()
        val dataDir = parcel.readString() ?: ""
        val sourceDir = parcel.readString() ?: ""
        val nativeLibDir = parcel.readString() ?: ""
        val guestDataDir = parcel.readString() ?: ""
        val slotToken = parcel.readLong()

        return ClientConfig(
            contractVersion = version,
            packageName = packageName,
            processName = processName,
            slotId = slotId,
            userId = userId,
            appId = appId,
            flags = flags,
            dataDir = dataDir,
            sourceDir = sourceDir,
            nativeLibDir = nativeLibDir,
            guestDataDir = guestDataDir,
            slotToken = slotToken,
        )
    }
}
