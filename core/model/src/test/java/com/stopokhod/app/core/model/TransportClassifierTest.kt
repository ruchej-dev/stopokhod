package com.stopokhod.app.core.model

import org.junit.Assert.assertEquals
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
    ) = TransportFeatures(
        steps = steps,
        activeDurationMs = durationMs,
        averageSpeedKmh = averageSpeedKmh,
        maxSpeedKmh = maxSpeedKmh,
        averageMotionMps2 = averageMotionMps2,
        peakMotionMps2 = averageMotionMps2 + 0.5f,
        motionSampleCount = motionSamples,
        gpsMoving = gpsMoving,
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
    fun `silent gps and no movement is unknown`() {
        val verdict =
            TransportClassifier.classify(
                features(steps = 0, averageMotionMps2 = 0f, motionSamples = 0, gpsMoving = false),
            )

        assertEquals(RouteTransport.UNKNOWN, verdict.transport)
    }
}
