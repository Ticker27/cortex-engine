package com.cortex.engine.api

/**
 * Everything a guest process needs to know before it can run its first line of
 * guest code. Serialized by the server, deserialized by the client process.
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
