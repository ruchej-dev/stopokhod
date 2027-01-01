package com.stopokhod.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** R8.2: transport classification from steps, motion and GPS speed. */
class TransportClassifierTest {
    private fun features(
        steps: Int = 0,
        durationMs: Long = 300_000L,
        averageSpeedKmh: Float = 0f,
        maxSpeedKmh: Float = 0f,
        averageMotionMps2: Float = 0f,
        motionSamples: Int = 50,
        gpsMoving: Boolean = true,
        sustainedCarMs: Long = 0L,
        fastDistanceMeters: Float = 0f,
    ) = TransportFeatures(
        steps = steps,
        activeDurationMs = durationMs,
        averageSpeedKmh = averageSpeedKmh,
        maxSpeedKmh = maxSpeedKmh,
        averageMotionMps2 = averageMotionMps2,
        peakMotionMps2 = averageMotionMps2 + 0.5f,
        motionSampleCount = motionSamples,
        gpsMoving = gpsMoving,
        sustainedCarMs = sustainedCarMs,
        fastDistanceMeters = fastDistanceMeters,
    )

    @Test
    fun `walking cadence and speed classify as walk`() {
        val verdict =
            TransportClassifier.classify(
                features(steps = 600, averageSpeedKmh = 5f, maxSpeedKmh = 7f, averageMotionMps2 = 1.2f),
            )

        assertEquals(RouteTransport.WALK, verdict.transport)
    }

    @Test
    fun `cycling speed with low cadence classifies as bike`() {
        val verdict =
            TransportClassifier.classify(
                features(steps = 0, averageSpeedKmh = 22f, maxSpeedKmh = 30f, averageMotionMps2 = 0.6f),
            )

        assertEquals(RouteTransport.BIKE, verdict.transport)
    }

    @Test
    fun `high speed classifies as car`() {
        val verdict =
            TransportClassifier.classify(
                features(steps = 10, averageSpeedKmh = 50f, maxSpeedKmh = 65f, averageMotionMps2 = 0.8f),
            )

        assertEquals(RouteTransport.CAR, verdict.transport)
    }

    @Test
    fun `a single gps spike during a long walk and rest is not a car`() {
        val verdict =
            TransportClassifier.classify(
                features(
                    steps = 1_000,
                    durationMs = 3_600_000L,
                    averageSpeedKmh = 1.5f,
                    maxSpeedKmh = 103f,
                    averageMotionMps2 = 0.1f,
                    sustainedCarMs = 2_000L,
                    fastDistanceMeters = 20f,
                ),
            )

        assertEquals(RouteTransport.WALK, verdict.transport)
        assertFalse(verdict.transport == RouteTransport.CAR)
    }

    @Test
    fun `sustained fast speed classifies as car even with noisy steps`() {
        val verdict =
            TransportClassifier.classify(
                features(
                    steps = 200,
                    durationMs = 600_000L,
                    averageSpeedKmh = 20f,
                    maxSpeedKmh = 55f,
                    averageMotionMps2 = 1.1f,
                    sustainedCarMs = 12_000L,
                    fastDistanceMeters = 150f,
                ),
            )

        assertEquals(RouteTransport.CAR, verdict.transport)
    }

    @Test
    fun `features of a raw route with an inaccurate spike stay walking`() {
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
            WorkoutSession(
                startedAtEpochMs = 0L,
                endedAtEpochMs = 100_000L,
                activeDurationMs = 100_000L,
                steps = 200,
                distanceMeters = 100f,
                averageSpeedKmh = 3.6f,
                maxSpeedKmh = 72f,
                stepLengthCm = 75f,
                source = null,
                usesGpsDistance = true,
                route = route,
            )

        val verdict = TransportClassifier.classify(TransportClassifier.featuresOf(session))

        assertEquals(RouteTransport.WALK, verdict.transport)
    }

    @Test
    fun `vehicle is detected by accelerometer when gps is jammed`() {
        val verdict =
            TransportClassifier.classify(
                features(
                    steps = 0,
                    averageSpeedKmh = 0f,
                    maxSpeedKmh = 0f,
                    averageMotionMps2 = 1.3f,
                    gpsMoving = false,
                ),
            )

        assertEquals(RouteTransport.CAR, verdict.transport)
    }

    @Test
    fun `slow gps with smooth vehicle vibration classifies as car`() {
        val verdict =
            TransportClassifier.classify(
                features(
                    steps = 1,
                    durationMs = 2_700_000L,
                    averageSpeedKmh = 8f,
                    maxSpeedKmh = 10f,
                    averageMotionMps2 = 1.1f,
                    gpsMoving = true,
                ),
            )

        assertEquals(RouteTransport.CAR, verdict.transport)
    }

    @Test
    fun `silent gps and no movement is unknown`() {
        val verdict =
            TransportClassifier.classify(
                features(steps = 0, averageMotionMps2 = 0f, motionSamples = 0, gpsMoving = false),
            )

        assertEquals(RouteTransport.UNKNOWN, verdict.transport)
    }
}
