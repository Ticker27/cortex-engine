package com.cortex.engine.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SlotAllocatorTest {

    private fun acquired(result: SlotResult): ISlot =
        (result as? SlotResult.Acquired)?.slot ?: throw AssertionError("not acquired: $result")

    @Test
    fun `hands out slots in order`() {
        val pool = SlotAllocator(2)
        assertEquals(0, acquired(pool.acquire("a")).id)
        assertEquals(1, acquired(pool.acquire("b")).id)
        assertTrue(pool.acquire("c") is SlotResult.NoFreeSlot)
    }

    @Test
    fun `re-entrant acquire keeps the same slot and token`() {
        val pool = SlotAllocator(2)
        val first = acquired(pool.acquire("a", 1))
        val second = acquired(pool.acquire("a", 1))

        assertEquals(1, second.id)
        assertEquals(first.token, second.token)
        assertEquals(1, pool.slots().count { !it.isFree })
    }

    @Test
    fun `asking for a different slot while holding one is refused`() {
        val pool = SlotAllocator(2)
        assertEquals(0, acquired(pool.acquire("a", 0)).id)

        assertTrue(pool.acquire("a", 1) is SlotResult.NoFreeSlot)
        assertEquals("a", pool.slotOf("a")?.packageName)
        assertNull(pool.slotOf("b"))
    }

    @Test
    fun `untargeted acquire of an existing owner returns its slot`() {
        val pool = SlotAllocator(3)
        val slot = acquired(pool.acquire("a", 2))
        assertEquals(slot.id, acquired(pool.acquire("a")).id)
    }

    @Test
    fun `release requires the minted token`() {
        val pool = SlotAllocator(1)
        val slot = acquired(pool.acquire("a"))

        assertFalse(pool.release(slot.id, slot.token + 1))
        assertFalse(pool.release(slot.id, 0))
        assertEquals("a", pool.slotOf("a")?.packageName)

        assertTrue(pool.release(slot.id, slot.token))
        assertTrue(pool.slotOf("a") == null)
        assertTrue(pool.slots().first().isFree)
    }

    @Test
    fun `a released slot mints a fresh token`() {
        val pool = SlotAllocator(1)
        val first = acquired(pool.acquire("a"))
        // Capture the minted token before release resets it to 0.
        val firstToken = first.token
        assertTrue(pool.release(first.id, firstToken))
        val second = acquired(pool.acquire("b"))

        assertNotEquals(firstToken, second.token)
        assertFalse(pool.release(second.id, firstToken))
        assertTrue(pool.release(second.id, second.token))
    }

    @Test
    fun `generation moves on acquire and release`() {
        val pool = SlotAllocator(1)
        val slot = pool.slots().first()
        val initial = slot.generation

        val owned = acquired(pool.acquire("a"))
        assertTrue(owned.generation > initial)

        val afterAcquire = owned.generation
        assertTrue(pool.release(owned.id, owned.token))
        assertTrue(pool.slots().first().generation > afterAcquire)
    }

    @Test
    fun `release of a free slot is a no-op that reports success`() {
        val pool = SlotAllocator(1)
        assertTrue(pool.release(0, 0))
    }

    @Test
    fun `unknown slot ids are refused`() {
        val pool = SlotAllocator(2)
        // The wire protocol uses -1 for "any slot"; the allocator itself only
        // accepts a concrete id, and the binder maps -1 onto the untargeted form.
        assertTrue(pool.acquire("a", -1) is SlotResult.NoFreeSlot)
        assertTrue(pool.acquire("a", 9) is SlotResult.NoFreeSlot)
        assertFalse(pool.release(9, 0))
    }

    @Test
    fun `evict clears ownership and moves the generation`() {
        val pool = SlotAllocator(1)
        val slot = acquired(pool.acquire("a"))
        val before = slot.generation

        assertTrue(pool.evict(slot.id))
        assertTrue(pool.slots().first().isFree)
        assertTrue(pool.slots().first().generation > before)
    }

    @Test
    fun `reset empties the pool`() {
        val pool = SlotAllocator(3)
        pool.acquire("a")
        pool.acquire("b")
        pool.acquire("c")

        pool.reset()
        assertEquals(0, pool.slots().count { !it.isFree })
        assertTrue(pool.acquire("d") is SlotResult.Acquired)
    }

    @Test
    fun `process names follow the prefix`() {
        val pool = SlotAllocator(2, processPrefix = ":slot")
        assertEquals(":slot0", pool.slots().first().processName)
    }

    @Test
    fun `slot count must be positive`() {
        try {
            SlotAllocator(0)
            throw AssertionError("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // a zero-slot pool cannot host anything
        }
    }
}
