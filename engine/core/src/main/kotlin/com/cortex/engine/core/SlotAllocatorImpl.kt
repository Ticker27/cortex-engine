package com.cortex.engine.core

import com.cortex.engine.api.ISlot
import com.cortex.engine.api.ISlotAllocator
import com.cortex.engine.api.SlotResult
import java.util.concurrent.atomic.AtomicLong

/**
 * Fixed pool of process slots.
 *
 * Slots are cheap to hand out and expensive to create, so allocation is a
 * bookkeeping problem, not a spawn: the slot process is already declared in the
 * manifest and is woken by starting one of its stub components.
 */
class SlotAllocatorImpl(slotCount: Int) : ISlotAllocator {

    class Slot(val index: Int) : ISlot {
        override val processName: String
            get() = "${Engine.SLOT_PROCESS_PREFIX}$index"

        @Volatile
        override var packageName: String? = null

        @Volatile
        override var generation: Long = 0L

        override val id: Int
            get() = index

        override val isFree: Boolean
            get() = packageName == null

        override fun toString(): String = "Slot($index, owner=$packageName, gen=$generation)"
    }

    private val lock = Any()
    private val slots: List<Slot> = List(slotCount) { Slot(it) }
    private val generations = AtomicLong(0)

    override fun acquire(packageName: String): SlotResult = synchronized(lock) {
        // Re-entrant acquire: the same package asking twice keeps its slot.
        slots.firstOrNull { it.packageName == packageName }?.let { return SlotResult.Acquired(it) }

        val free = slots.firstOrNull { it.isFree } ?: return SlotResult.NoFreeSlot
        free.packageName = packageName
        free.generation = generations.incrementAndGet()
        SlotResult.Acquired(free)
    }

    override fun acquire(packageName: String, slotId: Int): SlotResult = synchronized(lock) {
        // Re-entrant acquire: the same package asking twice keeps its slot.
        slots.firstOrNull { it.packageName == packageName }?.let { return SlotResult.Acquired(it) }

        val slot = slots.getOrNull(slotId) ?: return SlotResult.NoFreeSlot
        if (!slot.isFree) return SlotResult.NoFreeSlot
        slot.packageName = packageName
        slot.generation = generations.incrementAndGet()
        SlotResult.Acquired(slot)
    }

    override fun release(slotId: Int) {
        synchronized(lock) {
            val slot = slots.getOrNull(slotId) ?: return
            slot.packageName = null
            slot.generation = generations.incrementAndGet()
        }
    }

    override fun slotOf(packageName: String): ISlot? =
        synchronized(lock) { slots.firstOrNull { it.packageName == packageName } }

    override fun slots(): List<ISlot> = synchronized(lock) { slots.toList() }

    internal fun reset() {
        synchronized(lock) {
            slots.forEach {
                it.packageName = null
                it.generation = generations.incrementAndGet()
            }
        }
    }
}
