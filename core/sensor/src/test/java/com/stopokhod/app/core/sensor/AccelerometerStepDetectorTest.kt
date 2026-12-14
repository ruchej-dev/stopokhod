package com.stopokhod.app.core.sensor

import com.stopokhod.app.core.model.Sensitivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class AccelerometerStepDetectorTest {
    /** Synthetic walking: vertical acceleration 9.81 + A*sin(2π*t*f). */
    private fun walk(
        detector: AccelerometerStepDetector,
        samplesPerSecond: Int = 50,
        seconds: Int = 10,
        frequencyHz: Float = 2f,
        amplitude: Float = 3f,
        consumer: (Long) -> Unit = {},
    ): Int {
        var steps = 0
        val total = samplesPerSecond * seconds
        for (i in 0 until total) {
            val t = i.toFloat() / samplesPerSecond
            val magnitude = 9.81f + amplitude * sin(2.0 * PI * frequencyHz * t).toFloat()
            val timestampMs = i * (1000L / samplesPerSecond)
            if (detector.onSample(timestampMs, 0f, 0f, magnitude)) {
                steps++
                consumer(timestampMs)
            }
        }
        return steps
    }

    @Test
    fun `regular walking is detected`() {
        val detector = AccelerometerStepDetector(threshold = 1.6f, minIntervalMs = 370L)
        val steps = walk(detector)

        // Two steps per second for ten seconds, with room for the guard interval.
        assertTrue("detected steps: $steps", steps in 17..21)
    }

    @Test
    fun `standing still produces no steps`() {
        val detector = AccelerometerStepDetector(threshold = 1.6f, minIntervalMs = 370L)
        var steps = 0
        repeat(500) { i ->
            if (detector.onSample(i * 20L, 0f, 0f, 9.81f)) steps++
        }
        assertEquals(0, steps)
    }

    @Test
    fun `a high threshold rejects weak movement`() {
        val sensitive = AccelerometerStepDetector(threshold = 0.9f, minIntervalMs = 220L)
        val strict = AccelerometerStepDetector(threshold = 2.3f, minIntervalMs = 220L)

        val weakSensitive = walk(sensitive, amplitude = 1.2f)
        val weakStrict = walk(strict, amplitude = 1.2f)

        assertTrue("sensitive: $weakSensitive, strict: $weakStrict", weakSensitive > weakStrict)
        assertEquals(0, weakStrict)
    }

    @Test
    fun `the guard interval caps the step rate`() {
        val detector = AccelerometerStepDetector(threshold = 1.0f, minIntervalMs = 500L)
        var minGap = Long.MAX_VALUE
        var previous = -1L

        walk(
            detector,
            samplesPerSecond = 100,
            seconds = 10,
            frequencyHz = 4f, // very fast running
            amplitude = 4f,
        ) { timestamp ->
            if (previous >= 0) minGap = minOf(minGap, timestamp - previous)
            previous = timestamp
        }

        assertTrue("minimum interval: $minGap ms", minGap >= 500L)
    }

    @Test
    fun `the sensitivity setting drives the detector threshold`() {
        // Weak signal (1.5 m/s²): at sensitivity 1 the 2.38 threshold misses it, at 100 the
        // 0.8 threshold sees it.
        fun detectorFor(sensitivity: Sensitivity) =
            AccelerometerStepDetector(
                threshold = sensitivity.accelThreshold(),
                minIntervalMs = sensitivity.minStepIntervalMs(),
            )

        val strict = walk(detectorFor(Sensitivity.of(Sensitivity.Range.first)), amplitude = 1.5f)
        val sensitive = walk(detectorFor(Sensitivity.of(Sensitivity.Range.last)), amplitude = 1.5f)

        assertEquals(0, strict)
        assertTrue("the sensitive detector found: $sensitive", sensitive >= 15)
    }
}
