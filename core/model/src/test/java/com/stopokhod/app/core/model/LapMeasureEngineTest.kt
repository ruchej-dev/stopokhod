package com.stopokhod.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos

/** GPS lap measurement: distance, plausibility filtering, pause/resume segments and finishing. */
class LapMeasureEngineTest {
    private val startLat = 50.6610
    private val startLon = 36.1830
    private val metersPerDegreeLat = 110_540.0
    private val metersPerDegreeLon = 111_320.0 * cos(Math.toRadians(startLat))

    private fun north(meters: Double): Double = startLat + meters / metersPerDegreeLat

    @Test
    fun `accepted walking fixes accumulate distance and active time`() {
        val engine = LapMeasureEngine(nowMs = 0L)
        assertTrue(engine.addLocation(north(0.0), startLon, accuracyMeters = 3f, nowMs = 0L))
        assertTrue(engine.addLocation(north(5.0), startLon, accuracyMeters = 3f, nowMs = 5_000L))
        assertTrue(engine.addLocation(north(10.0), startLon, accuracyMeters = 3f, nowMs = 10_000L))

        val snapshot = engine.snapshot(nowMs = 12_000L)

        assertEquals(3, snapshot.pointCount)
        assertEquals(10f, snapshot.distanceMeters, 1.5f)
        assertEquals(12_000L, snapshot.elapsedMs)
        assertFalse(snapshot.paused)
    }

    @Test
    fun `poor accuracy and impossible jumps are rejected`() {
        val engine = LapMeasureEngine(nowMs = 0L)
        engine.addLocation(north(0.0), startLon, accuracyMeters = 3f, nowMs = 0L)
        assertFalse(engine.addLocation(north(2.0), startLon, accuracyMeters = 35f, nowMs = 1_000L))
        assertFalse(engine.addLocation(north(200.0), startLon, accuracyMeters = 4f, nowMs = 2_000L))
        assertTrue(engine.addLocation(north(2.0), startLon, accuracyMeters = 3f, nowMs = 2_000L))

        assertEquals(2, engine.snapshot(nowMs = 2_000L).pointCount)
    }

    @Test
    fun `pause freezes time and excludes movement before resuming`() {
        val engine = LapMeasureEngine(nowMs = 0L)
        engine.addLocation(north(0.0), startLon, accuracyMeters = 3f, nowMs = 0L)
        engine.addLocation(north(5.0), startLon, accuracyMeters = 3f, nowMs = 5_000L)

        engine.pause(nowMs = 5_000L)
        assertFalse(engine.addLocation(north(60.0), startLon, accuracyMeters = 3f, nowMs = 15_000L))
        val paused = engine.snapshot(nowMs = 20_000L)
        assertTrue(paused.paused)
        assertEquals(5_000L, paused.elapsedMs)
        assertEquals(5f, paused.distanceMeters, 1.5f)

        engine.resume(nowMs = 30_000L)
        assertTrue(engine.addLocation(north(100.0), startLon, accuracyMeters = 3f, nowMs = 35_000L))
        assertTrue(engine.addLocation(north(105.0), startLon, accuracyMeters = 3f, nowMs = 40_000L))
        val resumed = engine.snapshot(nowMs = 42_000L)
        assertFalse(resumed.paused)
        assertEquals(17_000L, resumed.elapsedMs)

        val result = engine.finish(nowMs = 45_000L)
        assertEquals(20_000L, result.durationMs)
        assertEquals(10f, result.distanceMeters, 3f)
        assertEquals(4, result.route.size)
    }

    @Test
    fun `finish is idempotent and returns the corrected route`() {
        val engine = LapMeasureEngine(nowMs = 0L, correctionEnabled = false)
        engine.addLocation(north(0.0), startLon, accuracyMeters = 3f, nowMs = 0L)
        engine.addLocation(north(50.0), startLon, accuracyMeters = 3f, nowMs = 40_000L)

        val first = engine.finish(nowMs = 40_000L)
        val second = engine.finish(nowMs = 90_000L)

        assertEquals(first, second)
        assertEquals(50f, first.distanceMeters, 1.5f)
        assertEquals(40_000L, first.durationMs)
        assertEquals(2, first.route.size)
    }

    @Test
    fun `lap length clamping keeps values inside the supported plan range`() {
        assertEquals(50f, WorkoutPlanSpec.clampLapLength(10f), 0.001f)
        assertEquals(999f, WorkoutPlanSpec.clampLapLength(1_500f), 0.001f)
        assertEquals(384f, WorkoutPlanSpec.clampLapLength(384f), 0.001f)
        assertEquals(
            WorkoutPlanSpec.DEFAULT_LAP_LENGTH_METERS,
            WorkoutPlanSpec.clampLapLength(Float.NaN),
            0.001f,
        )
    }
}
