package com.cortex.engine.api

/**
 * Path translation rules installed in the native layer.
 *
 * The Kotlin implementation ([com.cortex.engine.core.IoPolicyImpl]) owns an
 * [IoRuleTable] and mirrors every mutation into `libcortex.so` through JNI, so
 * the syscall hooks enforce exactly what [translate] reports. Rules are matched
 * longest-prefix-first and may be scoped to a single uid so that two slots never
 * see each other's rewrites.
 */
interface IIoPolicy {

    /**
     * Redirect every path under [from] to [to].
     *
     * @param uid owner of the rule, or [UID_ANY] for every process.
     * @param flags combination of [FLAG_RECURSIVE], [FLAG_DENY].
     */
    fun addRule(from: String, to: String, uid: Int = UID_ANY, flags: Int = FLAG_RECURSIVE)

    /** @return true when a rule with that exact source existed. */
    fun removeRule(from: String, uid: Int = UID_ANY): Boolean

    /** Target of [path] after translation, or [path] itself when no rule hits. */
    fun translate(path: String): String

    /** True when the rule set would deny access to [path]. */
    fun isDenied(path: String): Boolean

    /** Drop every rule. Used on teardown and between slot generations. */
    fun clear()

    /** Number of live rules; useful for diagnostics and tests. */
    fun size(): Int

    companion object {
        const val UID_ANY = -1
        const val FLAG_RECURSIVE = 1
        const val FLAG_DENY = 1 shl 1
    }
}
