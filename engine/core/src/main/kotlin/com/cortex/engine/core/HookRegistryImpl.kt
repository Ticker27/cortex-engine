package com.cortex.engine.core

import com.cortex.engine.api.IHookRegistry
import com.cortex.engine.api.MethodHandler
import java.util.concurrent.ConcurrentHashMap

/**
 * Write-once hook registry.
 *
 * A client process is short-lived and single-tenant; being able to add hooks
 * after guest code started would mean the same app behaves differently between
 * launches. Registration therefore closes as soon as the guest Application is
 * created ([seal]).
 */
class HookRegistryImpl : IHookRegistry {

    private val hooks = ConcurrentHashMap<String, IHookRegistry.RegisteredHook>()

    @Volatile
    private var sealed: Boolean = false

    override fun register(
        declaringClass: String,
        methodName: String,
        handler: MethodHandler,
        priority: Int,
    ): Boolean {
        if (sealed) return false
        val key = key(declaringClass, methodName)
        val entry = IHookRegistry.RegisteredHook(declaringClass, methodName, priority, handler)
        return hooks.putIfAbsent(key, entry) == null
    }

    override fun isHooked(declaringClass: String, methodName: String): Boolean =
        hooks.containsKey(key(declaringClass, methodName))

    override fun handlers(): List<IHookRegistry.RegisteredHook> =
        hooks.values.sortedWith(compareBy({ it.priority }, { it.declaringClass }, { it.methodName }))

    override fun seal() {
        sealed = true
    }

    override fun isSealed(): Boolean = sealed

    internal fun reset() {
        hooks.clear()
        sealed = false
    }

    private fun key(declaringClass: String, methodName: String): String =
        "$declaringClass#$methodName"
}
