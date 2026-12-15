package com.stopokhod.app.feature.workout

import com.stopokhod.app.core.designsystem.formatDuration
import com.stopokhod.app.core.model.WorkoutSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mapping of engine/session data into UI models: km conversion, chart normalization, duration. */
class WorkoutUiStateTest {
    @Test
    fun `chart points are normalized to the session maxima`() {
        val chart =
            buildChart(
                listOf(
                    WorkoutSample(0L, 0f, 0f, 0),
                    WorkoutSample(5_000L, 50f, 4f, 60),
                    WorkoutSample(10_000L, 100f, 5.5f, 130),
                ),
            )

        assertEquals(3, chart.points.size)
        assertEquals(0f, chart.points.first().x, TOLERANCE)
        assertEquals(1f, chart.points.last().x, TOLERANCE)
        assertEquals(1f, chart.points.last().distanceFraction, TOLERANCE)
        assertEquals(1f, chart.points.last().speedFraction, TOLERANCE)
        assertEquals(0.5f, chart.points[1].x, TOLERANCE)
        assertEquals(0.1f, chart.maxDistanceKm, TOLERANCE)
        assertEquals(5.5f, chart.maxSpeedKmh, TOLERANCE)
    }

    @Test
    fun `a single sample produces an empty chart`() {
        val chart = buildChart(listOf(WorkoutSample(0L, 0f, 0f, 0)))

        assertTrue(chart.points.isEmpty())
    }

    @Test
    fun `cadence helpers convert steps over time and speed over step length`() {
        assertEquals(123, cadenceSpm(6_400, 3_120_000L))
        assertEquals(0, cadenceSpm(100, 0L))
        assertEquals(136, speedKmhToSpm(6.1f, 75f))
        assertEquals(0, speedKmhToSpm(6.1f, 0f))
    }

    @Test
    fun `session and lap UI models carry cadence in steps per minute`() {
        val detail = sampleSession(1).toDetailUi()

        assertEquals(123, detail.summary.averageCadenceSpm)
        assertEquals(136, detail.summary.maxCadenceSpm)
        assertEquals(123, detail.laps.first().averageCadenceSpm)
        assertEquals(120, detail.chart.maxCadenceSpm)
    }

    @Test
    fun `duration is formatted as mm ss and h mm ss`() {
        assertEquals("00:00", formatDuration(0L))
        assertEquals("02:05", formatDuration(125_000L))
        assertEquals("1:01:05", formatDuration(3_665_000L))
    }

    private companion object {
        const val TOLERANCE = 0.001f
    }
}
