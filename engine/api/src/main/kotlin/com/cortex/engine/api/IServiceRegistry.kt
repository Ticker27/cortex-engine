package com.cortex.engine.api

import java.util.concurrent.ConcurrentHashMap

/**
 * Name → binder map owned by the server process.
 *
 * Deliberately string-keyed rather than AIDL-typed: a new manager can ship in a
 * minor release without regenerating stubs on both sides.
 */
interface IServiceRegistry {
    /** @return true when the name was free and the binder was stored. */
    fun register(name: String, binder: Any): Boolean
    fun unregister(name: String): Boolean
    fun resolve(name: String): Any?
    fun names(): Set<String>
}

class InMemoryServiceRegistry : IServiceRegistry {
    private val services = ConcurrentHashMap<String, Any>()

    override fun register(name: String, binder: Any): Boolean =
        services.putIfAbsent(name, binder) == null

    override fun unregister(name: String): Boolean = services.remove(name) != null

    override fun resolve(name: String): Any? = services[name]

    override fun names(): Set<String> = services.keys.toSet()
}
