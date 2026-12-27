package com.cortex.engine

import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Bounded FIFO queue for engine events (Phase 05, Master Architecture §10).
 *
 * Backpressure policy: the queue never grows past [capacity]. When full, the
 * oldest queued event is dropped to make room for the newest state change,
 * and [droppedCount] records every loss (drop-oldest, then drop-incoming if
 * the queue is still full). Dropping is explicit and observable — never a
 * silent unbounded buffer and never a blocked Binder thread.
 */
class BoundedEventQueue<E>(val capacity: Int) {
    init {
        require(capacity > 0) { "capacity must be positive" }
    }

    private val queue = ArrayBlockingQueue<E>(capacity)
    private val dropped = AtomicLong(0)

    val droppedCount: Long
        get() = dropped.get()

    val size: Int
        get() = queue.size

    /** Returns true if [event] was queued (possibly after dropping oldest). */
    fun offer(event: E): Boolean {
        if (queue.offer(event)) return true
        val oldest = queue.poll()
        if (oldest != null) {
            dropped.incrementAndGet()
            if (queue.offer(event)) return true
        }
        dropped.incrementAndGet()
        return false
    }

    /** Blocks up to [timeoutMs] for the next event; null on timeout/interrupt. */
    fun poll(timeoutMs: Long): E? {
        return try {
            queue.poll(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            null
        }
    }
}
