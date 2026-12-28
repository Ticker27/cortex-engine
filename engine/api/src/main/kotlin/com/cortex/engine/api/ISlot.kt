package com.cortex.engine.api

/**
 * One guest-app execution slot: a fixed process identity plus its stub set.
 *
 * A slot is either free or owned by exactly one package, and every ownership
 * change bumps [generation] so a stale client can detect that it was evicted.
 */
interface ISlot {
    val id: Int
    val processName: String

    /** Package currently owning the slot, null when free. */
    val packageName: String?
    val isFree: Boolean

    /** Monotonic counter bumped on every acquire and release. */
    val generation: Long

    /**
     * Opaque bearer token minted by `acquire`. `release`/`stop` require it, so
     * the control plane cannot be used to free a slot by a process that merely
     * knows its numeric id.
     */
    val token: Long
}

/** Result of an allocation attempt. */
sealed interface SlotResult {
    data class Acquired(val slot: ISlot) : SlotResult
    data object NoFreeSlot : SlotResult
}

interface ISlotAllocator {

    /** Number of slots in the pool. */
    val slotCount: Int

    /**
     * First free slot, or the slot [packageName] already owns (re-entrant
     * acquire). [SlotResult.NoFreeSlot] when the pool is exhausted.
     */
    fun acquire(packageName: String): SlotResult

    /**
     * A specific slot. Re-entrant only when [packageName] already owns *this*
     * slot; asking for a slot while holding a different one is [SlotResult.NoFreeSlot]
     * rather than a silent migration, because the caller's launch intent named a
     * concrete slot.
     */
    fun acquire(packageName: String, slotId: Int): SlotResult

    /**
     * Free a slot. @return true when [token] matched the current owner.
     */
    fun release(slotId: Int, token: Long): Boolean

    fun slotOf(packageName: String): ISlot?
    fun slots(): List<ISlot>
}
