package com.cortex.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Phase 05 bounded-event-queue policy tests (Master Architecture §10). */
class EventQueueTest {
    @Test
    fun preservesFifoOrderWithinCapacity() {
        val queue = BoundedEventQueue<String>(3)
        assertTrue(queue.offer("a"))
        assertTrue(queue.offer("b"))
        assertTrue(queue.offer("c"))
        assertEquals(0L, queue.droppedCount)
        assertEquals("a", queue.poll(10))
        assertEquals("b", queue.poll(10))
        assertEquals("c", queue.poll(10))
        assertNull(queue.poll(10))
    }

    @Test
    fun dropsOldestWhenFullAndCountsLoss() {
        val queue = BoundedEventQueue<String>(2)
        assertTrue(queue.offer("a"))
        assertTrue(queue.offer("b"))
        // Full: offering "c" must drop the oldest ("a"), never block or grow.
        assertTrue(queue.offer("c"))
        assertEquals(1L, queue.droppedCount)
        assertEquals(2, queue.size)
        assertEquals("b", queue.poll(10))
        assertEquals("c", queue.poll(10))
        assertNull(queue.poll(10))
    }

    @Test
    fun rejectsInvalidCapacity() {
        var threw = false
        try {
            BoundedEventQueue<String>(0)
        } catch (e: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }
}
