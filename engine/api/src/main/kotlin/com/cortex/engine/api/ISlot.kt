package com.cortex.engine.api

/** One guest-app execution slot: a fixed process identity plus its stub set. */
interface ISlot {
    val id: Int
    val processName: String

    /** Package currently owning the slot, null when free. */
    val packageName: String?
    val isFree: Boolean

    /** Monotonic counter bumped on every acquire; stale owners can detect eviction. */
    val generation: Long
}

/** Result of an allocation attempt. */
sealed interface SlotResult {
    data class Acquired(val slot: ISlot) : SlotResult
    data object NoFreeSlot : SlotResult
}

interface ISlotAllocator {
    fun acquire(packageName: String): SlotResult
    fun release(slotId: Int)
    fun slotOf(packageName: String): ISlot?
    fun slots(): List<ISlot>
}
