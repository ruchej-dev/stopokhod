package com.stopokhod.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** R8.6: rest auto-pause suggestion and silent step sensor warning. */
class WorkoutAdvisorTest {
    private fun sample(
        elapsedMs: Long,
        steps: Int,
        speedKmh: Float = 0f,
        motionMps2: Float = 0f,
        sampleCount: Int = 50,
        peakMotionMps2: Float = motionMps2,
    ) = WorkoutSample(
        elapsedMs = elapsedMs,
        distanceMeters = 0f,
        speedKmh = speedKmh,
        steps = steps,
        motionMps2 = motionMps2,
        peakMotionMps2 = peakMotionMps2,
        motionSampleCount = sampleCount,
    )

    private fun restSamples(
        durationMs: Long,
        steps: Int = 0,
    ) = (0..durationMs step 5_000L).map { elapsed ->
        if (elapsed < durationMs - 130_000L) {
            sample(elapsed, steps - 200, speedKmh = 4f, motionMps2 = 1.1f)
        } else {
            sample(elapsed, steps, speedKmh = 0f, motionMps2 = 0.05f)
        }
    }

    @Test
    fun `a long rest with no steps suggests pausing`() {
        val samples = restSamples(300_000L)
        val advisory = WorkoutAdvisor.advise(samples, elapsedMs = 300_000L, steps = 0)

        assertEquals(WorkoutAdvisory.REST_OFFER_PAUSE, advisory)
    }

    @Test
    fun `motion without steps warns about a silent step sensor`() {
        val samples =
            (0..150_000L step 5_000L).map { elapsed ->
                sample(elapsed, steps = 0, motionMps2 = 1.2f, peakMotionMps2 = 3.5f)
            }

        val advisory = WorkoutAdvisor.advise(samples, elapsedMs = 150_000L, steps = 0)

        assertEquals(WorkoutAdvisory.STEP_SENSOR_SILENT, advisory)
    }

    @Test
    fun `car at a traffic light does not trigger a rest suggestion`() {
        val samples =
            (0..300_000L step 5_000L).map { elapsed ->
                if (elapsed <= 60_000L) {
                    sample(elapsed, steps = 0, speedKmh = 50f, motionMps2 = 0.4f)
                } else {
                    sample(elapsed, steps = 0, speedKmh = 0f, motionMps2 = 0.05f)
                }
            }

        assertNull(WorkoutAdvisor.advise(samples, elapsedMs = 300_000L, steps = 0))
    }

    @Test
    fun `jammed gps in a vehicle does not trigger reminders`() {
        val samples =
            (0..150_000L step 5_000L).map { elapsed ->
                sample(elapsed, steps = 0, speedKmh = 0f, motionMps2 = 1.2f)
            }

        assertNull(WorkoutAdvisor.advise(samples, elapsedMs = 150_000L, steps = 0))
    }

    @Test
    fun `no reminder before the rest window has elapsed`() {
        val samples =
            (0..60_000L step 5_000L).map { elapsed ->
                sample(elapsed, steps = 0, motionMps2 = 0.05f)
            }

        assertNull(WorkoutAdvisor.advise(samples, elapsedMs = 60_000L, steps = 0))
    }
}
