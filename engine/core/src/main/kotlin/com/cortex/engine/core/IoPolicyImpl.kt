package com.cortex.engine.core

import com.cortex.engine.api.IIoPolicy
import com.cortex.engine.api.IoRuleTable

/**
 * Kotlin implementation of [IIoPolicy].
 *
 * Owns the canonical rule set ([IoRuleTable]) and mirrors every mutation into
 * the native hook table through [Native]. The native side never seeds a rule of
 * its own, so the hooks enforce exactly what [translate] reports.
 *
 * This is the single decision point: the UI reads from here, the hooks enforce
 * from the mirrored native table, and there is no third copy that could drift.
 */
class IoPolicyImpl : IIoPolicy {

    private val table = IoRuleTable()

    override fun addRule(from: String, to: String, uid: Int, flags: Int) {
        table.add(from, to, uid, flags)
        // Mirror into the native hook table.
        Native.addIoRule(from, to, uid, flags)
        EngineLog.d("IO policy: add rule $from -> $to (uid=$uid, flags=$flags)")
    }

    override fun removeRule(from: String, uid: Int): Boolean {
        val removed = table.remove(from, uid)
        if (removed) {
            Native.removeIoRule(from, uid)
            EngineLog.d("IO policy: removed rule $from (uid=$uid)")
        }
        return removed
    }

    override fun translate(path: String): String {
        return table.translate(path)
    }

    override fun isDenied(path: String): Boolean {
        return table.isDenied(path)
    }

    override fun clear() {
        table.clear()
        Native.clearIoRules()
        EngineLog.d("IO policy: cleared all rules")
    }

    override fun size(): Int {
        return table.size()
    }

    /** Snapshot of all rules, for diagnostics. */
    fun snapshot(): List<IoRuleTable.Rule> = table.snapshot()
}
