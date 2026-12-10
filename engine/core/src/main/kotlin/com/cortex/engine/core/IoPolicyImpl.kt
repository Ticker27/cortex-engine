package com.cortex.engine.core

import com.cortex.engine.api.IIoPolicy
import java.util.concurrent.ConcurrentHashMap

/**
 * Rule store that mirrors into the native table.
 *
 * The Kotlin copy exists so the policy is queryable (and testable) before the
 * native library installs its hooks, and so a failed JNI call cannot leave the
 * engine blind: both sides hold the same longest-prefix rule set.
 */
class IoPolicyImpl : IIoPolicy {

    private data class Rule(val to: String, val uid: Int, val flags: Int)

    private val rules = ConcurrentHashMap<String, Rule>()

    override fun addRule(from: String, to: String, uid: Int, flags: Int) {
        require(from.startsWith("/")) { "rule source must be absolute: $from" }
        require(to.startsWith("/")) { "rule target must be absolute: $to" }
        val previous = rules.put(from, Rule(to, uid, flags))
        if (previous == null) {
            Native.addIoRule(from, to, uid, flags)
        } else {
            // Target changed under the same source: replace natively as well.
            Native.removeIoRule(from, previous.uid)
            Native.addIoRule(from, to, uid, flags)
        }
    }

    override fun removeRule(from: String, uid: Int): Boolean {
        val removed = rules.remove(from) ?: return false
        Native.removeIoRule(from, removed.uid)
        return true
    }

    override fun translate(path: String): String {
        val hit = match(path) ?: return path
        if (hit.second.flags and IIoPolicy.FLAG_DENY != 0) return path
        val suffix = path.substring(hit.first.length)
        return hit.second.to + suffix
    }

    override fun isDenied(path: String): Boolean =
        match(path)?.second?.flags?.and(IIoPolicy.FLAG_DENY) != 0

    override fun clear() {
        rules.clear()
        Native.clearIoRules()
    }

    override fun size(): Int = rules.size

    /**
     * Longest matching prefix. Rules without [IIoPolicy.FLAG_RECURSIVE] only hit
     * on exact equality, which keeps a redirect of `/sdcard` from swallowing
     * `/sdcard2` — the bug that shipped in the reference implementation.
     */
    private fun matchesPathPrefix(path: String, prefix: String): Boolean {
        if (path == prefix) return true
        if (!path.startsWith(prefix)) return false
        return prefix.endsWith("/") || path.getOrNull(prefix.length) == '/'
    }

    private fun match(path: String): Pair<String, Rule>? {
        var best: Pair<String, Rule>? = null
        for ((from, rule) in rules) {
            val recursive = rule.flags and IIoPolicy.FLAG_RECURSIVE != 0
            val hit = if (recursive) matchesPathPrefix(path, from) else path == from
            if (!hit) continue
            if (best == null || from.length > best.first.length) best = from to rule
        }
        return best
    }
}
