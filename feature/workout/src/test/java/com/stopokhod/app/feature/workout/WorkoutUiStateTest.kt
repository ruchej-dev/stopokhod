package com.stopokhod.app.feature.workout

import com.stopokhod.app.core.designsystem.formatDuration
import com.stopokhod.app.core.model.RoutePoint
import com.stopokhod.app.core.model.RouteStop
import com.stopokhod.app.core.model.RouteTransport
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutLap
import com.stopokhod.app.core.model.WorkoutSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun `zoom levels end at a five minute chart window`() {
        val shortWorkout = chartZoomLevels(52 * 60_000L)
        assertEquals(1f, shortWorkout.first())
        assertEquals(10.4f, shortWorkout.last(), TOLERANCE)
        assertEquals(300_000f, 52 * 60_000f / shortWorkout.last(), TOLERANCE)
        assertEquals(listOf(1f), chartZoomLevels(4 * 60_000L))
        val longWorkout = chartZoomLevels(5_500_000L)
        assertEquals(300_000f, 5_500_000f / longWorkout.last(), TOLERANCE)
    }

    @Test
    fun `chart window zoom keeps the focus point visible and clamps bounds`() {
        val base = ChartWindow()
        val zoomed = base.zoomTo(2f)
        assertEquals(0.25f, zoomed.start, TOLERANCE)
        assertEquals(0.5f, zoomed.width, TOLERANCE)
        val focused = base.zoomTo(4f, focus = 0.1f)
        assertTrue(focused.start >= 0f && focused.end <= 1f)
        assertTrue(focused.start <= 0.1f && 0.1f <= focused.end)
        assertEquals(0.5f, zoomed.panBy(1f).start, TOLERANCE)
        assertEquals(0f, zoomed.panBy(-1f).start, TOLERANCE)
    }

    @Test
    fun `chart readout interpolates values at a time fraction`() {
        val chart =
            buildChart(
                listOf(
                    WorkoutSample(0L, 0f, 0f, 0),
                    WorkoutSample(5_000L, 50f, 4f, 60),
                    WorkoutSample(10_000L, 100f, 5.5f, 130),
                ),
            )
        val middle = chartReadoutAt(chart, 0.25f)!!
        assertEquals(2_500L, middle.elapsedMs)
        assertEquals(25f, middle.distanceMeters, 0.01f)
        assertEquals(2f, middle.speedKmh, 0.01f)
        val end = chartReadoutAt(chart, 1.5f)!!
        assertEquals(10_000L, end.elapsedMs)
        assertEquals(100f, end.distanceMeters, 0.01f)
        assertEquals(5.5f, end.speedKmh, 0.01f)
        assertTrue(chartReadoutAt(WorkoutChartUi(), 0.5f) == null)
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
    fun `vehicle route gets the vehicle flag and its gap is excluded from length`() {
        val startLat = 50.6610
        val metersPerDegreeLat = 110_540.0
        val carRoute =
            (0..20).map { index ->
                com.stopokhod.app.core.model.RoutePoint(
                    latitude = startLat + index * 50.0 / metersPerDegreeLat,
                    longitude = 36.1830,
                    elapsedMs = index * 2_000L,
                    accuracyMeters = 3f,
                )
            }
        val session =
            sampleSession(1).copy(
                usesGpsDistance = true,
                activeDurationMs = 40_000L,
                route = carRoute,
            )
        val summary = session.toDetailUi().summary
        assertTrue(summary.vehicleSuspected)
        assertEquals(1000f, summary.routeLengthMeters, 150f)
        assertFalse(
            sampleSession(1)
                .copy(usesGpsDistance = true)
                .toDetailUi()
                .summary.vehicleSuspected,
        )
    }

    @Test
    fun `legacy car verdict from raw inaccurate points is revalidated on the cleaned route`() {
        val startLat = 50.6610
        val metersPerDegreeLat = 110_540.0
        val route = mutableListOf<RoutePoint>()
        for (index in 0..20) {
            if (index == 10) {
                route +=
                    RoutePoint(
                        latitude = startLat + 60.0 / metersPerDegreeLat,
                        longitude = 36.1830,
                        elapsedMs = index * 5_000L,
                        accuracyMeters = 40f,
                    )
            }
            route +=
                RoutePoint(
                    latitude = startLat + index * 5.0 / metersPerDegreeLat,
                    longitude = 36.1830,
                    elapsedMs = index * 5_000L,
                    accuracyMeters = 3f,
                )
        }
        val session =
            sampleSession(1).copy(
                usesGpsDistance = true,
                route = route,
                routeTransport = RouteTransport.CAR,
                routeTransportConfidence = 0.95f,
            )

        val summary = session.toDetailUi().summary

        assertEquals(RouteTransport.WALK, summary.transport)
        assertFalse(summary.vehicleSuspected)
        assertTrue(summary.maxSpeedKmh < 45f)
    }

    @Test
    fun `legacy walk verdict is revalidated as car for a coarse city route`() {
        val startLat = 50.6610
        val startLon = 36.1830
        val metersPerDegreeLat = 110_540.0
        val metersPerDegreeLon = 111_320.0 * kotlin.math.cos(Math.toRadians(startLat))
        val accuracies = listOf(60f, 80f, 100f)
        val route =
            (0..11).map { index ->
                RoutePoint(
                    latitude = startLat + index * 300.0 / metersPerDegreeLat,
                    longitude = startLon,
                    elapsedMs = index * 20_000L,
                    accuracyMeters = accuracies[index % accuracies.size],
                )
            }
        val session =
            sampleSession(1).copy(
                usesGpsDistance = true,
                activeDurationMs = 220_000L,
                steps = 1,
                distanceMeters = 0f,
                averageSpeedKmh = 0f,
                maxSpeedKmh = 0f,
                route = route,
                routeTransport = RouteTransport.WALK,
                routeTransportConfidence = 0.6f,
                samples = emptyList(),
            )

        val summary = session.toDetailUi().summary

        assertEquals(RouteTransport.CAR, summary.transport)
        assertTrue(summary.vehicleSuspected)
        assertTrue("Expected cleaned GPS distance, got ${summary.distanceMeters}", summary.distanceMeters > 1_000f)
        assertTrue("Expected car speed, got ${summary.maxSpeedKmh}", summary.maxSpeedKmh > 45f)
    }

    @Test
    fun `gps laps are recomputed from the corrected route instead of stale zero values`() {
        val startLat = 50.6610
        val metersPerDegreeLat = 110_540.0
        val route =
            (0..40).map { index ->
                com.stopokhod.app.core.model.RoutePoint(
                    latitude = startLat + index * 50.0 / metersPerDegreeLat,
                    longitude = 36.1830,
                    elapsedMs = index * 2_000L,
                    accuracyMeters = 3f,
                )
            }
        val session =
            sampleSession(1).copy(
                usesGpsDistance = true,
                kind = WorkoutKind.FREE,
                lapLengthMeters = null,
                goalLaps = null,
                route = route,
                laps =
                    listOf(
                        WorkoutLap(1, 40_000L, 80, 0f, 0f),
                        WorkoutLap(2, 40_000L, 60, 0f, 0f),
                    ),
            )

        val laps = session.toDetailUi().laps

        assertEquals(2, laps.size)
        assertTrue(laps[0].distanceMeters > 500f)
        assertTrue(laps[0].averageSpeedKmh > 40f)
        assertTrue(laps[1].distanceMeters > 250f)
        assertTrue(laps[1].averageSpeedKmh > 20f)
        assertEquals(laps[0].distanceMeters + laps[1].distanceMeters, session.toDetailUi().summary.distanceMeters, 150f)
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

    @Test
    fun `ghost gps movement is excluded from reliable gps distance`() {
        val route =
            listOf(
                RoutePoint(50.6610, 36.1830, 0L, 3f),
                RoutePoint(50.6620, 36.1830, 20_000L, 3f),
            )
        val samples =
            (0..20_000L step 5_000L).map { elapsed ->
                WorkoutSample(
                    elapsedMs = elapsed,
                    distanceMeters = 0f,
                    speedKmh = 5f,
                    steps = 0,
                    motionMps2 = 0.05f,
                    motionSampleCount = 50,
                )
            }
        val session =
            sampleSession(1).copy(
                usesGpsDistance = true,
                route = route,
                samples = samples,
                routeTransport = RouteTransport.UNKNOWN,
            )

        val summary = session.toDetailUi().summary

        assertTrue(summary.motionValidated)
        assertTrue(summary.motionUnconfirmedDistanceMeters > 50f)
        assertEquals(0f, summary.distanceMeters, 0.01f)
        assertTrue(summary.routeLengthMeters > 50f)
    }

    @Test
    fun `motion aggregates and transport are mapped from the session`() {
        val session =
            sampleSession(1).copy(
                routeTransport = RouteTransport.BIKE,
                routeTransportConfidence = 0.8f,
                motionValidated = true,
                motionConfirmedDistanceMeters = 120f,
                motionUnconfirmedDistanceMeters = 5f,
                motionGapConfirmedMs = 15_000L,
                samples =
                    listOf(
                        WorkoutSample(
                            elapsedMs = 5_000L,
                            distanceMeters = 10f,
                            speedKmh = 5f,
                            steps = 10,
                            motionMps2 = 1.1f,
                            peakMotionMps2 = 2.4f,
                            motionPeakCount = 3,
                            lateralPeakMps2 = 0.7f,
                            motionSampleCount = 50,
                        ),
                    ),
            )

        val summary = session.toDetailUi().summary

        assertEquals(RouteTransport.BIKE, summary.transport)
        assertEquals(0.8f, summary.transportConfidence, 0.001f)
        assertFalse(summary.vehicleSuspected)
        assertEquals(1.1f, summary.motionAverageMps2, 0.01f)
        assertEquals(2.4f, summary.motionPeakMps2, 0.001f)
        assertEquals(3, summary.motionPeakCount)
        assertEquals(0.7f, summary.motionLateralPeakMps2, 0.001f)
        assertEquals(120f, summary.motionConfirmedDistanceMeters, 0.001f)
        assertEquals(5f, summary.motionUnconfirmedDistanceMeters, 0.001f)
        assertEquals(15_000L, summary.motionConfirmedGapMs)
    }

    @Test
    fun `detail maps stored stops and detects stops for older sessions`() {
        val stored =
            RouteStop(
                startElapsedMs = 10_000L,
                endElapsedMs = 190_000L,
                durationMs = 180_000L,
                steps = 120,
                distanceMeters = 60f,
                latitude = 55.75,
                longitude = 37.60,
                radiusMeters = 50f,
            )
        val detail = sampleSession(1).copy(stops = listOf(stored)).toDetailUi()

        assertEquals(1, detail.stops.size)
        assertEquals(180_000L, detail.stops.single().durationMs)
        assertEquals(120, detail.stops.single().steps)

        val route =
            (0..40).map { index ->
                RoutePoint(
                    latitude = 50.6610 + (index % 2) * 0.00002,
                    longitude = 36.1830 + (index % 3) * 0.00002,
                    elapsedMs = index * 10_000L,
                    accuracyMeters = 3f,
                )
            }
        val samples =
            (0..400_000L step 5_000L).map { elapsed ->
                WorkoutSample(elapsed, 0f, 0f, (elapsed / 1000).toInt(), motionMps2 = 1.1f, motionSampleCount = 50)
            }
        val detected = sampleSession(1).copy(stops = emptyList(), route = route, samples = samples).toDetailUi()

        assertEquals(1, detected.stops.size)
        assertTrue(detected.stops.single().durationMs >= 180_000L)
    }

    private companion object {
        const val TOLERANCE = 0.001f
    }
}
