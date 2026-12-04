package com.cortex.engine.api

/**
 * Registry for framework hooks.
 *
 * A hook is identified by `(declaringClass, methodName)` and implemented by an
 * [MethodHandler]. The registry is populated once per client process before
 * guest code starts; later registrations are rejected so that behaviour cannot
 * change underneath a running app.
 */
interface IHookRegistry {

    /**
     * @param priority lower runs first; use to order dependent hooks.
     * @return true when the hook was accepted (first registration wins).
     */
    fun register(
        declaringClass: String,
        methodName: String,
        handler: MethodHandler,
        priority: Int = DEFAULT_PRIORITY,
    ): Boolean

    fun isHooked(declaringClass: String, methodName: String): Boolean

    fun handlers(): List<RegisteredHook>

    /** Freeze the registry; further calls to [register] return false. */
    fun seal()

    fun isSealed(): Boolean

    data class RegisteredHook(
        val declaringClass: String,
        val methodName: String,
        val priority: Int,
        val handler: MethodHandler,
    )

    companion object {
        const val DEFAULT_PRIORITY = 100
    }
}

/**
 * Implemented by the engine; invoked from the native layer when the hooked
 * method runs.
 *
 * [args] are the original arguments, [receiver] the instance (`null` for
 * static methods). Returning [Result.Pass] forwards to the original
 * implementation, [Result.Replace] short-circuits it.
 */
interface MethodHandler {
    fun invoke(receiver: Any?, args: Array<Any?>): Result

    sealed interface Result {
        /** Run the original method with these (possibly rewritten) arguments. */
        data class Pass(val args: Array<Any?>) : Result

        /** Do not call the original; return this value instead. */
        data class Replace(val value: Any?) : Result
    }
}
