package com.stopokhod.app.sensor

import com.stopokhod.app.data.Sensitivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class AccelerometerStepDetectorTest {
    /** Синтетическая «ходьба»: вертикальное ускорение 9.81 + A*sin(2π*t*f). */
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
    fun `обычная ходьба распознаётся`() {
        val detector = AccelerometerStepDetector(threshold = 1.6f, minIntervalMs = 370L)
        val steps = walk(detector)

        // 2 шага в секунду × 10 секунд, с допуском на защитный интервал.
        assertTrue("распознано шагов: $steps", steps in 17..21)
    }

    @Test
    fun `покой не даёт шагов`() {
        val detector = AccelerometerStepDetector(threshold = 1.6f, minIntervalMs = 370L)
        var steps = 0
        repeat(500) { i ->
            if (detector.onSample(i * 20L, 0f, 0f, 9.81f)) steps++
        }
        assertEquals(0, steps)
    }

    @Test
    fun `высокий порог отсекает слабые колебания`() {
        val sensitive = AccelerometerStepDetector(threshold = 0.9f, minIntervalMs = 220L)
        val strict = AccelerometerStepDetector(threshold = 2.3f, minIntervalMs = 220L)

        val weakSensitive = walk(sensitive, amplitude = 1.2f)
        val weakStrict = walk(strict, amplitude = 1.2f)

        assertTrue("чувствительный: $weakSensitive, строгий: $weakStrict", weakSensitive > weakStrict)
        assertEquals(0, weakStrict)
    }

    @Test
    fun `защитный интервал не даёт считать чаще предела`() {
        val detector = AccelerometerStepDetector(threshold = 1.0f, minIntervalMs = 500L)
        var minGap = Long.MAX_VALUE
        var previous = -1L

        walk(
            detector,
            samplesPerSecond = 100,
            seconds = 10,
            frequencyHz = 4f, // очень быстрый «бег»
            amplitude = 4f,
        ) { timestamp ->
            if (previous >= 0) minGap = minOf(minGap, timestamp - previous)
            previous = timestamp
        }

        assertTrue("минимальный интервал: $minGap мс", minGap >= 500L)
    }

    @Test
    fun `настройка чувствительности управляет порогом детектора`() {
        // Слабый сигнал (1.5 м/с²): при чувствительности 1 порог 2.38 его не видит,
        // при 100 порог 0.8 — видит.
        fun detectorFor(sensitivity: Int) =
            AccelerometerStepDetector(
                threshold = Sensitivity.accelThreshold(sensitivity),
                minIntervalMs = Sensitivity.minStepIntervalMs(sensitivity),
            )

        val strict = walk(detectorFor(Sensitivity.MIN), amplitude = 1.5f)
        val sensitive = walk(detectorFor(Sensitivity.MAX), amplitude = 1.5f)

        assertEquals(0, strict)
        assertTrue("чувствительный детектор нашёл: $sensitive", sensitive >= 15)
    }
}
