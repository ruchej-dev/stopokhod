package com.stopokhod.app.core.tracking

import org.junit.Assert.assertEquals
import org.junit.Test

class StepBufferTest {
    private var now = 0L
    private val flushed = mutableListOf<Int>()
    private var notified = 0
    private val buffer =
        StepBuffer(
            now = { now },
            flush = { flushed += it },
            notify = { notified++ },
        )

    @Test
    fun `steps are batched and flushed after the interval`() {
        buffer.addSteps(1)
        buffer.addSteps(1)
        assertEquals(emptyList<Int>(), flushed)

        now = 3_000L
        buffer.addSteps(1)

        assertEquals(listOf(3), flushed)
    }

    @Test
    fun `a hundred pending steps flush and notify immediately`() {
        buffer.addSteps(100)

        assertEquals(listOf(100), flushed)
        assertEquals(1, notified)
    }

    @Test
    fun `flush now writes the pending batch`() {
        buffer.addSteps(5)
        buffer.flushNow()

        assertEquals(listOf(5), flushed)
    }

    @Test
    fun `a raw counter update notifies immediately when the count jumps`() {
        buffer.notifyCounter(0)
        buffer.notifyCounter(150)

        assertEquals(2, notified)
    }
}
