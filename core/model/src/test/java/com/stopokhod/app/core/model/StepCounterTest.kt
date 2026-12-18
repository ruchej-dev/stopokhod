package com.stopokhod.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class StepCounterTest {
    private val counter = StepCounter()

    @Test
    fun `first event does not add steps`() {
        val update = counter.onRaw(StepCounter.State(), raw = 12_345f, day = LocalDate.parse("2024-05-01"))

        assertEquals(0, update.state.steps)
        assertEquals(12_345f, update.state.lastRaw, 0.001f)
        assertNull(update.closedDay)
    }

    @Test
    fun `steps grow by the counter delta`() {
        var state = counter.onRaw(StepCounter.State(), 1_000f, LocalDate.parse("2024-05-01")).state
        state = counter.onRaw(state, 1_100f, LocalDate.parse("2024-05-01")).state
        state = counter.onRaw(state, 1_280f, LocalDate.parse("2024-05-01")).state

        assertEquals(280, state.steps)
    }

    @Test
    fun `repeated value adds no steps`() {
        var state = counter.onRaw(StepCounter.State(), 1_000f, LocalDate.parse("2024-05-01")).state
        state = counter.onRaw(state, 1_000f, LocalDate.parse("2024-05-01")).state

        assertEquals(0, state.steps)
    }

    @Test
    fun `reboot resets the counter and counts only plausible steps since boot`() {
        val day = LocalDate.parse("2024-05-01")
        var state = counter.onRaw(StepCounter.State(), 5_000f, day, elapsedRealtimeMs = 600_000L).state
        state = counter.onRaw(state, 5_200f, day, elapsedRealtimeMs = 660_000L).state
        assertEquals(200, state.steps)

        // The phone was rebooted: the counter restarted at 20 and elapsedRealtime went back.
        val afterReboot = counter.onRaw(state, 20f, day, elapsedRealtimeMs = 20_000L)

        assertEquals(220, afterReboot.state.steps)
        assertEquals(20f, afterReboot.state.lastRaw, 0.001f)
        assertEquals(20_000L, afterReboot.state.lastRawAtMs)
    }

    @Test
    fun `counter reset without a reboot is treated as a new baseline only`() {
        val day = LocalDate.parse("2024-05-01")
        var state = counter.onRaw(StepCounter.State(), 1_000f, day, elapsedRealtimeMs = 100_000L).state
        state = counter.onRaw(state, 1_100f, day, elapsedRealtimeMs = 200_000L).state
        assertEquals(100, state.steps)

        // Same boot (monotonic time moved forward), but the hardware counter went backwards.
        val reset = counter.onRaw(state, 20f, day, elapsedRealtimeMs = 300_000L)

        assertEquals(100, reset.state.steps)
        assertEquals(20f, reset.state.lastRaw, 0.001f)
        assertEquals(300_000L, reset.state.lastRawAtMs)
    }

    @Test
    fun `a huge raw jump inside a short interval is ignored`() {
        val day = LocalDate.parse("2024-05-01")
        val state = counter.onRaw(StepCounter.State(), 1_000f, day, elapsedRealtimeMs = 100_000L).state

        val update = counter.onRaw(state, 1_100f, day, elapsedRealtimeMs = 110_000L)

        // 100 steps in 10 seconds is faster than running; 50 is accepted below.
        assertEquals(0, update.state.steps)
        assertEquals(1_100f, update.state.lastRaw, 0.001f)

        val plausible =
            counter.onRaw(
                counter.onRaw(StepCounter.State(), 1_000f, day, elapsedRealtimeMs = 100_000L).state,
                1_050f,
                day,
                elapsedRealtimeMs = 110_000L,
            )
        assertEquals(50, plausible.state.steps)
    }

    @Test
    fun `day change closes the previous day and resets`() {
        var state = counter.onRaw(StepCounter.State(), 1_000f, LocalDate.parse("2024-05-01")).state
        state = counter.onRaw(state, 1_500f, LocalDate.parse("2024-05-01")).state
        assertEquals(500, state.steps)

        val nextDay = counter.onRaw(state, 1_600f, LocalDate.parse("2024-05-02"))

        assertEquals(LocalDate.parse("2024-05-01"), nextDay.closedDay)
        assertEquals(500, nextDay.closedSteps)
        assertEquals(0, nextDay.state.steps)
        assertEquals(LocalDate.parse("2024-05-02"), nextDay.state.day)
    }

    @Test
    fun `garbage sensor jump is ignored`() {
        var state = counter.onRaw(StepCounter.State(), 1_000f, LocalDate.parse("2024-05-01")).state
        state = counter.onRaw(state, 500_000f, LocalDate.parse("2024-05-01")).state

        assertEquals(0, state.steps)
        // The raw value is still stored to avoid carrying the error forward.
        assertEquals(500_000f, state.lastRaw, 0.001f)
    }

    @Test
    fun `steps keep counting after a garbage jump`() {
        var state = counter.onRaw(StepCounter.State(), 1_000f, LocalDate.parse("2024-05-01")).state
        state = counter.onRaw(state, 500_000f, LocalDate.parse("2024-05-01")).state
        state = counter.onRaw(state, 500_100f, LocalDate.parse("2024-05-01")).state

        assertEquals(100, state.steps)
    }

    @Test
    fun `ready-made steps are added`() {
        val update = counter.onDelta(StepCounter.State(), delta = 42, day = LocalDate.parse("2024-05-01"))

        assertEquals(42, update.state.steps)
        assertEquals(LocalDate.parse("2024-05-01"), update.state.day)
    }

    @Test
    fun `ready-made steps respect the day change`() {
        var state = counter.onDelta(StepCounter.State(), 100, LocalDate.parse("2024-05-01")).state
        val nextDay = counter.onDelta(state, 7, LocalDate.parse("2024-05-02"))

        assertEquals(LocalDate.parse("2024-05-01"), nextDay.closedDay)
        assertEquals(100, nextDay.closedSteps)
        assertEquals(7, nextDay.state.steps)
        state = nextDay.state
        assertEquals(7, state.steps)
    }

    @Test
    fun `ready-made steps are capped by the max delta`() {
        val update =
            counter.onDelta(
                StepCounter.State(),
                delta = 10_000,
                day = LocalDate.parse("2024-05-01"),
                maxDelta = 500,
            )

        assertEquals(500, update.state.steps)
    }

    @Test
    fun `negative delta is ignored`() {
        val update = counter.onDelta(StepCounter.State(), delta = -30, day = LocalDate.parse("2024-05-01"))

        assertEquals(0, update.state.steps)
    }

    // Day rollover without sensor events (docs/AUDIT.md P0-3).

    @Test
    fun `day change without sensor events closes the previous day`() {
        var state = counter.onRaw(StepCounter.State(), 1_000f, LocalDate.parse("2024-05-01")).state
        state = counter.onRaw(state, 1_500f, LocalDate.parse("2024-05-01")).state

        val update = counter.onDayChange(state, LocalDate.parse("2024-05-02"))

        assertEquals(LocalDate.parse("2024-05-01"), update.closedDay)
        assertEquals(500, update.closedSteps)
        assertEquals(LocalDate.parse("2024-05-02"), update.state.day)
        assertEquals(0, update.state.steps)
    }

    @Test
    fun `day change invalidates the raw counter so the gap is not counted`() {
        var state = counter.onRaw(StepCounter.State(), 1_000f, LocalDate.parse("2024-05-01")).state
        state = counter.onRaw(state, 1_500f, LocalDate.parse("2024-05-01")).state

        val rolled = counter.onDayChange(state, LocalDate.parse("2024-05-02")).state
        val firstEvent = counter.onRaw(rolled, 9_000f, LocalDate.parse("2024-05-02"))

        assertEquals(0, firstEvent.state.steps)
        assertEquals(9_000f, firstEvent.state.lastRaw, 0.001f)
    }

    @Test
    fun `day change on an empty state just adopts the new day`() {
        val update = counter.onDayChange(StepCounter.State(), LocalDate.parse("2024-05-02"))

        assertNull(update.closedDay)
        assertEquals(LocalDate.parse("2024-05-02"), update.state.day)
        assertEquals(0, update.state.steps)
    }

    @Test
    fun `day change is a no-op for the same day`() {
        val state = counter.onRaw(StepCounter.State(), 1_000f, LocalDate.parse("2024-05-01")).state
        val update = counter.onDayChange(state, LocalDate.parse("2024-05-01"))

        assertEquals(state, update.state)
        assertNull(update.closedDay)
    }

    @Test
    fun `a day without steps is still reported to history`() {
        val state = counter.onDayChange(StepCounter.State(), LocalDate.parse("2024-05-01")).state

        val update = counter.onDayChange(state, LocalDate.parse("2024-05-02"))

        assertEquals(LocalDate.parse("2024-05-01"), update.closedDay)
        assertEquals(0, update.closedSteps)
    }
}
