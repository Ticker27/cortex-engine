package com.cortex.engine.api

/**
 * Longest-prefix path rule table — the single decision point for the IO policy.
 *
 * Pure JVM: the Kotlin side and the native hook table are both driven from here,
 * so a rule added by the engine is enforced by the hooks and reported by the UI
 * from the same source. Previously the native layer seeded its own hard-coded
 * rules, which made one path translate two different ways depending on which
 * side answered.
 *
 * Matching rules:
 *  - A rule is `(from, to, uid, flags)`. `uid == UID_ANY` applies to every
 *    process; otherwise only the owning uid sees it.
 *  - The **longest** matching `from` wins, so a narrow rule can override a broad
 *    one.
 *  - Without [IIoPolicy.FLAG_RECURSIVE] a rule hits on exact equality only.
 *  - With [IIoPolicy.FLAG_RECURSIVE] a rule also hits on `from + "/"` prefixes,
 *    i.e. a **path boundary**, not a bare string prefix. `/sdcard` therefore
 *    does not swallow `/sdcard2`.
 *  - A deny rule never rewrites; it reports "deny" and the caller turns that
 *    into `EACCES`. A deeper allow rule still overrides a broader deny.
 */
class IoRuleTable {

    data class Rule(val from: String, val to: String, val uid: Int, val flags: Int) {
        val recursive: Boolean get() = flags and IIoPolicy.FLAG_RECURSIVE != 0
        val deny: Boolean get() = flags and IIoPolicy.FLAG_DENY != 0
    }

    private data class Key(val from: String, val uid: Int)

    private val lock = Any()
    private val rules = LinkedHashMap<Key, Rule>()

    /** Normalize a rule source: absolute, no trailing slash (except root). */
    private fun normalize(path: String): String {
        if (path.isEmpty()) return path
        if (path == "/") return path
        var end = path.length
        while (end > 1 && path[end - 1] == '/') end--
        return path.substring(0, end)
    }

    fun add(from: String, to: String, uid: Int = IIoPolicy.UID_ANY, flags: Int = IIoPolicy.FLAG_RECURSIVE) {
        require(from.startsWith("/")) { "rule source must be absolute: $from" }
        require(to.startsWith("/")) { "rule target must be absolute: $to" }
        val key = Key(normalize(from), uid)
        synchronized(lock) { rules[key] = Rule(key.from, to, uid, flags) }
    }

    fun remove(from: String, uid: Int = IIoPolicy.UID_ANY): Boolean {
        val key = Key(normalize(from), uid)
        synchronized(lock) { return rules.remove(key) != null }
    }

    fun clear() = synchronized(lock) { rules.clear() }

    fun size(): Int = synchronized(lock) { rules.size }

    fun snapshot(): List<Rule> = synchronized(lock) { rules.values.toList() }

    /** Winning rule for [path], or null. */
    fun match(path: String, uid: Int): Rule? = synchronized(lock) {
        var best: Rule? = null
        for (rule in rules.values) {
            if (rule.uid != uid && rule.uid != IIoPolicy.UID_ANY) continue
            if (!hits(rule, path)) continue
            if (best == null || rule.from.length > best.from.length) best = rule
        }
        best
    }

    /**
     * Translate [path] for [uid]. Returns [path] unchanged when nothing matches
     * or when the winning rule denies — a denied path must not be rewritten
     * somewhere else, the caller fails it with `EACCES`.
     */
    fun translate(path: String, uid: Int = IIoPolicy.UID_ANY): String {
        val rule = match(path, uid) ?: return path
        if (rule.deny) return path
        return rule.to + path.substring(rule.from.length)
    }

    fun isDenied(path: String, uid: Int = IIoPolicy.UID_ANY): Boolean =
        match(path, uid)?.deny == true

    private fun hits(rule: Rule, path: String): Boolean {
        if (!rule.recursive) return path == rule.from
        if (path == rule.from) return true
        if (rule.from == "/") return path.startsWith("/")
        return path.startsWith(rule.from + "/")
    }

    override fun toString(): String = synchronized(lock) {
        "IoRuleTable(${rules.size} rule(s)): " + rules.values.joinToString { "${it.from}->${it.to}" }
    }
}
