package com.stopokhod.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Workout engine: distance from steps, cadence-derived speed, manual and automatic laps, pause and
 * chart samples (docs/AGENTS.md §4 rule 23).
 */
class WorkoutEngineTest {
    private fun config(kind: WorkoutKind = WorkoutKind.FREE) =
        WorkoutEngine.Config(
            stepLengthCm = 75f,
            source = StepSourceType.STEP_DETECTOR,
            kind = kind,
        )

    private fun freeEngine() =
        WorkoutEngine(
            config = config(),
            startedAtEpochMs = WALL_START,
            nowMs = 1_000L,
        )

    private fun lapsEngine(
        autoLap: Boolean = true,
        goalLaps: Int? = null,
    ) = WorkoutEngine(
        config =
            WorkoutEngine.Config(
                stepLengthCm = 75f,
                source = StepSourceType.STEP_DETECTOR,
                kind = WorkoutKind.LAPS,
                lapLengthMeters = 400f,
                autoLap = autoLap,
                goalLaps = goalLaps,
            ),
        startedAtEpochMs = WALL_START,
        nowMs = 1_000L,
    )

    @Test
    fun `steps turn into distance at the configured step length`() {
        val engine = freeEngine()
        val snapshot = engine.onSteps(100, nowMs = 2_000L, maxDelta = 5_000)

        assertEquals(100, snapshot.steps)
        assertEquals(75f, snapshot.distanceMeters, TOLERANCE)
        assertEquals(1_000L, snapshot.elapsedMs)
    }

    @Test
    fun `cadence and speed come from the step interval`() {
        val engine = freeEngine()
        var snapshot = engine.onSteps(1, nowMs = 1_000L, maxDelta = 5_000)
        // 100 steps per minute: one step every 600 ms, 10 steps over 5.4 s.
        for (step in 1..9) {
            snapshot = engine.onSteps(1, nowMs = 1_000L + step * 600L, maxDelta = 5_000)
        }
        snapshot = engine.onTick(nowMs = 6_400L)

        assertEquals(10, snapshot.steps)
        assertEquals(111, snapshot.cadenceSpm)
        assertEquals(83.25f, snapshot.metersPerMinute, 0.5f)
        assertEquals(5.0f, snapshot.speedKmh, 0.1f)
        assertTrue(snapshot.maxSpeedKmh > 0f)
    }

    @Test
    fun `cadence decays to zero when no steps arrive`() {
        val engine = freeEngine()
        engine.onSteps(5, nowMs = 1_000L, maxDelta = 5_000)
        val farTick = engine.onTick(nowMs = 30_000L)

        assertEquals(0, farTick.cadenceSpm)
        assertEquals(0f, farTick.speedKmh, TOLERANCE)
    }

    @Test
    fun `cumulative counter uses the first event as a baseline`() {
        val engine = freeEngine()
        val baseline = engine.onCounter(5_000f, nowMs = 1_000L, maxDelta = 5_000)
        assertEquals(0, baseline.steps)

        val next = engine.onCounter(5_020f, nowMs = 6_000L, maxDelta = 5_000)
        assertEquals(20, next.steps)
        assertEquals(15f, next.distanceMeters, TOLERANCE)
    }

    @Test
    fun `implausible counter jumps are ignored`() {
        val engine = freeEngine()
        engine.onCounter(1_000f, nowMs = 1_000L, maxDelta = 100)
        val next = engine.onCounter(5_000f, nowMs = 2_000L, maxDelta = 100)

        assertEquals(0, next.steps)
    }

    @Test
    fun `manual lap records the current partial lap in free mode`() {
        val engine = freeEngine()
        engine.onSteps(8, nowMs = 7_000L, maxDelta = 5_000)
        val snapshot = engine.addLap(nowMs = 7_000L)

        assertEquals(1, snapshot.laps.size)
        assertEquals(8, snapshot.laps.first().steps)
        assertEquals(6f, snapshot.laps.first().distanceMeters, TOLERANCE)
        assertEquals(2, snapshot.currentLapIndex)
        assertTrue(snapshot.laps.first().averageSpeedKmh > 0f)
    }

    @Test
    fun `manual lap without steps still closes an empty lap`() {
        val engine = freeEngine()
        val snapshot = engine.addLap(nowMs = 2_000L)

        assertEquals(1, snapshot.laps.size)
        assertEquals(0, snapshot.laps.first().steps)
        assertEquals(0f, snapshot.laps.first().distanceMeters, TOLERANCE)
        assertEquals(2, snapshot.currentLapIndex)
    }

    @Test
    fun `auto lap closes at the exact lap length and carries the overshoot`() {
        val engine = lapsEngine(autoLap = true, goalLaps = 10)
        // 534 steps × 75 cm = 400.5 m: one estimated lap plus 0.5 m overshoot.
        val snapshot = engine.onSteps(534, nowMs = 401_000L, maxDelta = 5_000)

        assertEquals(1, snapshot.laps.size)
        val lap = snapshot.laps.first()
        assertEquals(1, lap.index)
        assertEquals(534, lap.steps)
        assertEquals(400f, lap.distanceMeters, TOLERANCE)
        assertEquals(2, snapshot.currentLapIndex)
        assertEquals(400.5f, snapshot.distanceMeters, TOLERANCE)
        assertEquals(0.5f, snapshot.currentLapDistanceMeters, 0.01f)
        assertTrue(lap.averageSpeedKmh > 0f)
    }

    @Test
    fun `two automatic laps accumulate exact distance`() {
        val engine = lapsEngine(autoLap = true)
        engine.onSteps(534, nowMs = 401_000L, maxDelta = 5_000)
        val snapshot = engine.onSteps(533, nowMs = 801_000L, maxDelta = 5_000)

        assertEquals(2, snapshot.laps.size)
        assertEquals(400f, snapshot.laps[1].distanceMeters, TOLERANCE)
        assertEquals(800.25f, snapshot.distanceMeters, 0.01f)
        assertEquals(3, snapshot.currentLapIndex)
    }

    @Test
    fun `manual lap in laps mode counts as a full lap length`() {
        val engine = lapsEngine(autoLap = true)
        engine.onSteps(100, nowMs = 80_000L, maxDelta = 5_000)
        val snapshot = engine.addLap(nowMs = 80_000L)

        assertEquals(1, snapshot.laps.size)
        assertEquals(400f, snapshot.laps.first().distanceMeters, TOLERANCE)
        assertEquals(100, snapshot.laps.first().steps)
        assertEquals(400f, snapshot.distanceMeters, TOLERANCE)
        assertEquals(0f, snapshot.currentLapDistanceMeters, TOLERANCE)
    }

    @Test
    fun `with auto lap off laps are only closed manually`() {
        val engine = lapsEngine(autoLap = false)
        val snapshot = engine.onSteps(534, nowMs = 401_000L, maxDelta = 5_000)

        assertTrue(snapshot.laps.isEmpty())
        assertEquals(400.5f, snapshot.currentLapDistanceMeters, TOLERANCE)
        assertEquals(400.5f, snapshot.distanceMeters, TOLERANCE)
    }

    @Test
    fun `finishing mid-lap keeps the partial distance out of the lap list`() {
        val engine = lapsEngine(autoLap = true, goalLaps = 10)
        engine.onSteps(100, nowMs = 80_000L, maxDelta = 5_000)
        val session = engine.finish(nowMs = 80_000L, endedAtEpochMs = WALL_START + 79_000L)

        assertTrue(session.laps.isEmpty())
        assertEquals(75f, session.distanceMeters, TOLERANCE)
        assertEquals(WorkoutKind.LAPS, session.kind)
        assertEquals(400f, session.lapLengthMeters ?: 0f, TOLERANCE)
        assertEquals(10, session.goalLaps)
    }

    @Test
    fun `pause freezes active time and clears speed`() {
        val engine = freeEngine()
        engine.onSteps(10, nowMs = 5_000L, maxDelta = 5_000)
        val paused = engine.pause(nowMs = 5_000L)
        val later = engine.onTick(nowMs = 65_000L)

        assertTrue(paused.paused)
        assertEquals(4_000L, paused.elapsedMs)
        assertEquals(0f, paused.speedKmh, TOLERANCE)
        assertEquals(4_000L, later.elapsedMs)

        val resumed = engine.resume(nowMs = 70_000L)
        assertFalse(resumed.paused)
        val afterTick = engine.onTick(nowMs = 75_000L)
        assertEquals(9_000L, afterTick.elapsedMs)
    }

    @Test
    fun `samples are recorded every five seconds and on finish`() {
        val engine = freeEngine()
        engine.onSteps(10, nowMs = 5_000L, maxDelta = 5_000)
        engine.onTick(nowMs = 10_000L)
        engine.onTick(nowMs = 16_000L)
        val session = engine.finish(nowMs = 20_000L, endedAtEpochMs = WALL_START + 19_000L)

        assertTrue(session.samples.size >= 3)
        assertEquals(0L, session.samples.first().elapsedMs)
        assertEquals(19_000L, session.activeDurationMs)
        assertEquals(19_000L, session.endedAtEpochMs - session.startedAtEpochMs)
        assertEquals(WorkoutKind.FREE, session.kind)
    }

    @Test
    fun `finish closes the last lap and computes the average speed`() {
        val engine = freeEngine()
        engine.onSteps(12, nowMs = 7_000L, maxDelta = 5_000)
        val session = engine.finish(nowMs = 7_000L, endedAtEpochMs = WALL_START + 6_000L)

        assertEquals(12, session.steps)
        assertEquals(9f, session.distanceMeters, TOLERANCE)
        assertEquals(1, session.laps.size)
        assertEquals(12, session.laps.first().steps)
        assertEquals(9f / 6f * 3.6f, session.averageSpeedKmh, 0.01f)
        assertEquals(StepSourceType.STEP_DETECTOR, session.source)
        assertEquals(75f, session.stepLengthCm, TOLERANCE)
    }

    @Test
    fun `acceleration samples are aggregated as RMS in the next chart sample`() {
        val engine = freeEngine()
        engine.onMotionSample(3f)
        engine.onMotionSample(4f)
        engine.onTick(nowMs = 6_000L)
        engine.onMotionSample(0f)
        engine.onTick(nowMs = 12_000L)

        val samples = engine.finish(nowMs = 12_000L, endedAtEpochMs = WALL_START + 11_000L).samples
        val first = samples.first { it.elapsedMs > 0L }
        assertEquals(3.535f, first.motionMps2, 0.02f)
        assertEquals(0f, samples.last().motionMps2, 0.001f)
    }

    @Test
    fun `finish is idempotent`() {
        val engine = freeEngine()
        engine.onSteps(3, nowMs = 2_000L, maxDelta = 5_000)
        val first = engine.finish(nowMs = 2_000L, endedAtEpochMs = WALL_START + 1_000L)
        val second = engine.finish(nowMs = 9_000L, endedAtEpochMs = WALL_START + 8_000L)

        assertEquals(first, second)
    }

    @Test
    fun `gps distance and speed replace step estimates in a free workout`() {
        val engine =
            WorkoutEngine(
                config =
                    WorkoutEngine.Config(
                        stepLengthCm = 75f,
                        source = StepSourceType.STEP_DETECTOR,
                        kind = WorkoutKind.FREE,
                        useGpsDistance = true,
                    ),
                startedAtEpochMs = WALL_START,
                nowMs = 1_000L,
            )
        engine.onSteps(100, nowMs = 5_000L, maxDelta = 5_000)
        val snapshot = engine.onGpsSample(distanceDeltaMeters = 42f, speedKmh = 7.2f, nowMs = 5_000L)

        assertEquals(42f, snapshot.distanceMeters, TOLERANCE)
        assertEquals(7.2f, snapshot.speedKmh, TOLERANCE)
        assertEquals(120f, snapshot.metersPerMinute, 0.01f)
        assertEquals(100, snapshot.steps)
    }

    @Test
    fun `gps samples are ignored when the switch is off or in laps mode`() {
        val free = freeEngine()
        free.onSteps(100, nowMs = 5_000L, maxDelta = 5_000)
        val freeSnapshot = free.onGpsSample(50f, 9f, nowMs = 5_000L)
        assertEquals(75f, freeSnapshot.distanceMeters, TOLERANCE)

        val laps = lapsEngine(autoLap = false)
        laps.onSteps(100, nowMs = 5_000L, maxDelta = 5_000)
        val lapsSnapshot = laps.onGpsSample(50f, 9f, nowMs = 5_000L)
        assertEquals(75f, lapsSnapshot.distanceMeters, TOLERANCE)
    }

    @Test
    fun `finish records whether gps distance was used`() {
        val engine =
            WorkoutEngine(
                config =
                    WorkoutEngine.Config(
                        stepLengthCm = 75f,
                        source = StepSourceType.STEP_DETECTOR,
                        kind = WorkoutKind.FREE,
                        useGpsDistance = true,
                    ),
                startedAtEpochMs = WALL_START,
                nowMs = 1_000L,
            )
        engine.onGpsSample(100f, 5f, nowMs = 20_000L)
        val session = engine.finish(nowMs = 20_000L, endedAtEpochMs = WALL_START + 19_000L)

        assertTrue(session.usesGpsDistance)
        assertEquals(100f, session.distanceMeters, TOLERANCE)
    }

    @Test
    fun `step accumulator handles baseline reboot and junk deltas`() {
        val accumulator = StepAccumulator()
        assertEquals(0, accumulator.onRaw(1_000f, maxDelta = 100))
        assertEquals(25, accumulator.onRaw(1_025f, maxDelta = 100))
        assertEquals(0, accumulator.onRaw(10f, maxDelta = 100))
        assertEquals(0, accumulator.onRaw(5_000f, maxDelta = 100))
        assertEquals(7, accumulator.onDelta(7, maxDelta = 100))
        assertEquals(100, accumulator.onDelta(500, maxDelta = 100))
    }

    @Test
    fun `motion samples aggregate rms peak count and lateral acceleration`() {
        val engine = freeEngine()
        engine.onMotionSample(MotionReading(dynamicMps2 = 0.4f, lateralMps2 = 0.3f))
        engine.onMotionSample(MotionReading(dynamicMps2 = 2.0f, lateralMps2 = 1.1f))
        engine.onMotionSample(MotionReading(dynamicMps2 = 1.8f))
        engine.onMotionSample(MotionReading(dynamicMps2 = 0.2f))
        engine.onMotionSample(MotionReading(dynamicMps2 = 1.7f))
        engine.onTick(nowMs = 6_000L)

        val samples = engine.finish(nowMs = 6_000L, endedAtEpochMs = WALL_START + 5_000L).samples
        val sample = samples.first { it.motionSampleCount == 5 }

        assertTrue(sample.motionMps2 > 1f)
        assertEquals(2.0f, sample.peakMotionMps2, 0.001f)
        assertEquals(2, sample.motionPeakCount)
        assertEquals(1.1f, sample.lateralPeakMps2, 0.001f)
        assertEquals(5, sample.motionSampleCount)
    }

    @Test
    fun `rest reminder is suppressed when reminders are disabled`() {
        val engine =
            WorkoutEngine(
                config =
                    WorkoutEngine.Config(
                        stepLengthCm = 75f,
                        source = StepSourceType.STEP_DETECTOR,
                        remindersEnabled = false,
                    ),
                startedAtEpochMs = WALL_START,
                nowMs = 0L,
            )
        for (elapsed in 0..150_000L step 5_000L) {
            engine.onTick(nowMs = elapsed)
        }

        assertEquals(null, engine.snapshot(150_000L).advisory)
    }

    private companion object {
        const val WALL_START = 1_700_000_000_000L
        const val TOLERANCE = 0.01f
    }
}
