package com.cortex.engine.api

import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicLong

/**
 * Fixed pool of process slots — pure JVM, no Android dependency, so the
 * allocation rules are unit-testable.
 *
 * Slots are cheap to hand out and expensive to create, so allocation is a
 * bookkeeping problem, not a spawn: the slot process is already declared in the
 * manifest and is woken by starting one of its stub components.
 *
 * Rules, in order:
 *  1. `acquire(pkg, id)` where `pkg` already owns `id` returns that slot
 *     unchanged (re-entrant; the host re-launches an already-running app).
 *  2. `acquire(pkg, id)` where `pkg` owns a *different* slot is refused. The
 *     caller asked for a concrete slot; silently landing elsewhere would put the
 *     guest's storage and task affinity in the wrong process.
 *  3. Otherwise the requested slot, or the first free one for the untargeted
 *     form, is claimed and a fresh [ISlot.token] is minted.
 *  4. `release`/`stop` require the token; a wrong token is not an error, it is
 *     a refusal (`false`).
 */
class SlotAllocator(
    override val slotCount: Int,
    private val processPrefix: String = ":p",
) : ISlotAllocator {

    init {
        require(slotCount > 0) { "slotCount must be positive" }
    }

    class Slot(val index: Int, override val processName: String) : ISlot {
        @Volatile
        override var packageName: String? = null

        @Volatile
        override var generation: Long = 0L

        @Volatile
        override var token: Long = 0L

        override val id: Int get() = index
        override val isFree: Boolean get() = packageName == null

        override fun toString(): String =
            "Slot($index, owner=$packageName, gen=$generation, token=..)"
    }

    private val lock = Any()
    private val slots: List<Slot> = List(slotCount) { Slot(it, processPrefix + it) }
    private val generations = AtomicLong(0)
    private val tokens = AtomicLong(SecureRandom().nextLong())

    private fun nextToken(): Long = tokens.incrementAndGet()

    private fun bump(): Long = generations.incrementAndGet()

    override fun acquire(packageName: String): SlotResult = synchronized(lock) {
        slots.firstOrNull { it.packageName == packageName }?.let { return SlotResult.Acquired(it) }

        val free = slots.firstOrNull { it.isFree } ?: return SlotResult.NoFreeSlot
        claim(free, packageName)
        SlotResult.Acquired(free)
    }

    override fun acquire(packageName: String, slotId: Int): SlotResult = synchronized(lock) {
        val owned = slots.firstOrNull { it.packageName == packageName }
        if (owned != null) {
            // Re-entrant only for the slot actually named by the caller.
            return if (owned.id == slotId) {
                SlotResult.Acquired(owned)
            } else {
                SlotResult.NoFreeSlot
            }
        }

        val slot = slots.getOrNull(slotId) ?: return SlotResult.NoFreeSlot
        if (!slot.isFree) return SlotResult.NoFreeSlot
        claim(slot, packageName)
        SlotResult.Acquired(slot)
    }

    private fun claim(slot: Slot, packageName: String) {
        slot.packageName = packageName
        slot.generation = bump()
        slot.token = nextToken()
    }

    override fun release(slotId: Int, token: Long): Boolean = synchronized(lock) {
        val slot = slots.getOrNull(slotId) ?: return false
        if (slot.isFree) return true
        if (slot.token != token) return false
        slot.packageName = null
        slot.token = 0L
        slot.generation = bump()
        true
    }

    /** Force a slot free; used only by the engine's own teardown paths. */
    fun evict(slotId: Int): Boolean = synchronized(lock) {
        val slot = slots.getOrNull(slotId) ?: return false
        if (slot.isFree) return false
        slot.packageName = null
        slot.token = 0L
        slot.generation = bump()
        true
    }

    override fun slotOf(packageName: String): ISlot? =
        synchronized(lock) { slots.firstOrNull { it.packageName == packageName } }

    override fun slots(): List<ISlot> = synchronized(lock) { slots.toList() }

    /** Drop every owner; generations still move so stale holders notice. */
    fun reset() = synchronized(lock) {
        slots.forEach {
            it.packageName = null
            it.token = 0L
            it.generation = bump()
        }
    }
}
