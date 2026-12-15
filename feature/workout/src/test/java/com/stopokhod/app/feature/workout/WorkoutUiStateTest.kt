package com.stopokhod.app.feature.workout

import com.stopokhod.app.core.designsystem.formatDuration
import com.stopokhod.app.core.model.WorkoutLap
import com.stopokhod.app.core.model.WorkoutSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/** Mapping of engine/session data into UI models: km conversion, chart normalization, duration. */
class WorkoutUiStateTest {
    @Test
    fun `active lap rows are cached until a lap is appended`() {
        val cache = ActiveLapUiCache()
        val first = listOf(WorkoutLap(1, 60_000L, 100, 100f, 6f))
        val mapped = cache.map(first)
        val copy = listOf(WorkoutLap(1, 60_000L, 100, 100f, 6f))
        assertSame(mapped, cache.map(copy))

        val longer = first + WorkoutLap(2, 60_000L, 110, 110f, 6.6f)
        val extended = cache.map(longer)
        assertNotSame(mapped, extended)
        assertEquals(2, extended.size)
        assertSame(extended, cache.map(longer.toList()))
    }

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
    fun `history cards carry a normalized route preview when a route exists`() {
        val withRoute = sampleSession(1).toHistoryUi()
        val withoutRoute = sampleSession(1).copy(route = emptyList(), usesGpsDistance = false).toHistoryUi()

        assertEquals(11, withRoute.routePreview.points.size)
        assertTrue(withRoute.routePreview.points.all { it.x in 0f..1f && it.y in 0f..1f })
        assertTrue(withoutRoute.routePreview.points.isEmpty())
    }

    @Test
    fun `duration is formatted as mm ss and h mm ss`() {
        assertEquals("00:00", formatDuration(0L))
        assertEquals("02:05", formatDuration(125_000L))
        assertEquals("1:01:05", formatDuration(3_665_000L))
    }

    @Test
    fun `month calendar cells align to the locale first day and mark workout days`() {
        val month = YearMonth.of(2025, 5)
        val workoutDay = LocalDate.of(2025, 5, 12)
        val today = LocalDate.of(2025, 5, 15)

        val mondayFirst = buildMonthCells(month, mapOf(workoutDay to 2), DayOfWeek.MONDAY, today)
        val sundayFirst = buildMonthCells(month, mapOf(workoutDay to 2), DayOfWeek.SUNDAY, today)

        // 1 May 2025 is Thursday: 3 leading blanks for Monday-first, 4 for Sunday-first.
        assertEquals(3, mondayFirst.indexOfFirst { it.date != null })
        assertEquals(4, sundayFirst.indexOfFirst { it.date != null })
        assertEquals(0, mondayFirst.size % 7)
        val cell = mondayFirst.first { it.date == workoutDay }
        assertEquals(2, cell.count)
        assertTrue(mondayFirst.first { it.date == today }.isToday)
    }

    private companion object {
        const val TOLERANCE = 0.001f
    }
}
