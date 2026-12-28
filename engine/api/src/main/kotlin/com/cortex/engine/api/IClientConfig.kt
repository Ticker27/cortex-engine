package com.cortex.engine.api

/**
 * Everything a guest process needs to know before it can run its first line of
 * guest code. Serialized by the server, deserialized by the client process.
 *
 * Field order is the wire format: `ClientConfig` writes and reads these in
 * declaration order, so append new fields at the end and bump
 * [EngineContract.VERSION].
 */
interface IClientConfig {
    val contractVersion: Int
    val packageName: String
    val processName: String
    val slotId: Int
    val userId: Int
    val appId: Int
    val flags: Int
    val dataDir: String
    val sourceDir: String
    val nativeLibDir: String

    /** Guest-visible data dir (`/data/user/<userId>/<pkg>`), mapped by the IO policy. */
    val guestDataDir: String

    /** Bearer token for the slot; required by release/stop. */
    val slotToken: Long
}

/** Engine surface exposed to the host application and to the stubs. */
interface IEngine {
    val role: EngineRole
    val isInstalled: Boolean

    /** Idempotent. Safe to call from every process of the host app. */
    fun install(context: Any)

    /** Only meaningful on SERVER. */
    fun registry(): IServiceRegistry
}
