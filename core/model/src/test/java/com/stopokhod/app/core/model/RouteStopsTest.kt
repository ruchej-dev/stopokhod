package com.stopokhod.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** R8.3: automatic stops for long dwell within a small radius. */
class RouteStopsTest {
    private val baseLat = 50.6610
    private val baseLon = 36.1830
    private val metersPerDegreeLat = 110_540.0
    private val metersPerDegreeLon = 70_000.0

    private fun point(
        northMeters: Double,
        eastMeters: Double,
        elapsedMs: Long,
    ) = RoutePoint(
        latitude = baseLat + northMeters / metersPerDegreeLat,
        longitude = baseLon + eastMeters / metersPerDegreeLon,
        elapsedMs = elapsedMs,
        accuracyMeters = 3f,
    )

    private fun movingSamples(
        durationMs: Long,
        stepsPerSample: Int,
    ) = (0..durationMs step 5_000L).map { elapsed ->
        WorkoutSample(
            elapsedMs = elapsed,
            distanceMeters = elapsed / 1000f * 1.2f,
            speedKmh = 4f,
            steps = (elapsed / 5_000L).toInt() * stepsPerSample,
            motionMps2 = 1.1f,
            motionSampleCount = 50,
        )
    }

    @Test
    fun `shop visit is a stop even while walking inside`() {
        // Walk around inside a 30 m radius for 6 minutes.
        val route =
            (0..36).map { index ->
                val angle = index * 0.7
                point(
                    northMeters = 25 * kotlin.math.sin(angle),
                    eastMeters = 25 * kotlin.math.cos(angle),
                    elapsedMs = index * 10_000L,
                )
            }
        val stops = StopDetector.detect(route, movingSamples(360_000L, stepsPerSample = 8))

        assertEquals(1, stops.size)
        val stop = stops.single()
        assertEquals(360_000L, stop.durationMs)
        assertTrue(stop.steps > 200)
        assertTrue(stop.distanceMeters > 0f)
        assertEquals(50f, stop.radiusMeters, 0.01f)
        assertEquals(baseLat, stop.latitude, 0.001)
    }

    @Test
    fun `staying at home is a stop`() {
        val route =
            (0..90).map { index ->
                point(northMeters = (index % 3) * 2.0, eastMeters = 0.0, elapsedMs = index * 6_000L)
            }

        val stops = StopDetector.detect(route, movingSamples(540_000L, stepsPerSample = 1))

        assertEquals(1, stops.size)
        assertEquals(540_000L, stops.single().durationMs)
    }

    @Test
    fun `a traffic light shorter than three minutes is not a stop`() {
        val route =
            (0..6).map { index ->
                point(northMeters = 0.0, eastMeters = 0.0, elapsedMs = index * 10_000L)
            }

        assertTrue(StopDetector.detect(route, movingSamples(60_000L, 0)).isEmpty())
    }

    @Test
    fun `gps jamming does not create a false stop`() {
        val jammed =
            listOf(
                point(0.0, 0.0, 0L),
                point(0.0, 0.0, 10_000L),
                // GPS silent for 6 minutes; next fix arrives close by.
                point(5.0, 5.0, 370_000L),
                point(5.0, 5.0, 380_000L),
            )

        assertTrue(StopDetector.detect(jammed, movingSamples(380_000L, 0)).isEmpty())
    }

    @Test
    fun `quiet gps blackout indoors is a stop`() {
        val route =
            listOf(
                point(0.0, 0.0, 0L),
                point(1.0, 1.0, 10_000L),
                // GPS disappears inside the building for six minutes.
                point(2.0, 2.0, 370_000L),
                point(3.0, 3.0, 380_000L),
            )
        val samples =
            (0..380_000L step 5_000L).map { elapsed ->
                WorkoutSample(
                    elapsedMs = elapsed,
                    distanceMeters = 0f,
                    speedKmh = 0f,
                    steps = 0,
                    motionMps2 = 0.02f,
                    motionSampleCount = 50,
                )
            }

        val stops = StopDetector.detect(route, samples)

        assertEquals(1, stops.size)
        assertEquals(380_000L, stops.single().durationMs)
    }

    @Test
    fun `walking across the radius is not a stop`() {
        val route =
            (0..60).map { index ->
                point(northMeters = 0.0, eastMeters = index * 10.0, elapsedMs = index * 5_000L)
            }

        assertTrue(StopDetector.detect(route, movingSamples(300_000L, 8)).isEmpty())
    }
}
