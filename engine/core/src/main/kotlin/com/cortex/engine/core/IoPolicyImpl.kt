package com.cortex.engine.core

import android.os.Process
import com.cortex.engine.api.IIoPolicy
import com.cortex.engine.api.IoRuleTable

/**
 * Rule store that mirrors into the native table.
 *
 * [IoRuleTable] is the single decision point: every rule added here is
 * mirrored into `libengine.so` through JNI, so the syscall hooks enforce
 * exactly what [translate] reports. The Kotlin copy exists so the policy is
 * queryable (and testable) before the native library installs its hooks, and
 * so a failed JNI call cannot leave the engine blind — but the two sides can
 * never disagree, because the native layer never seeds a rule of its own.
 */
class IoPolicyImpl : IIoPolicy {

    private val table = IoRuleTable()

    override fun addRule(from: String, to: String, uid: Int, flags: Int) {
        table.add(from, to, uid, flags)
        Native.addIoRule(from, to, uid, flags)
    }

    override fun removeRule(from: String, uid: Int): Boolean {
        val removed = table.remove(from, uid)
        if (removed) Native.removeIoRule(from, uid)
        return removed
    }

    override fun translate(path: String): String =
        table.translate(path, currentUid())

    override fun isDenied(path: String): Boolean =
        table.isDenied(path, currentUid())

    override fun clear() {
        table.clear()
        Native.clearIoRules()
    }

    override fun size(): Int = table.size()

    /** Diagnostics: the rules as the table holds them, in insertion order. */
    fun snapshot(): List<IoRuleTable.Rule> = table.snapshot()

    private fun currentUid(): Int =
        runCatching { Process.myUid() }.getOrDefault(IIoPolicy.UID_ANY)
}
