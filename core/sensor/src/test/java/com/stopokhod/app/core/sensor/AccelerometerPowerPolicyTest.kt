package com.stopokhod.app.core.sensor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccelerometerPowerPolicyTest {
    private val policy = AccelerometerPowerPolicy(restTimeoutMs = 1_000L)

    @Test
    fun `the first sample only starts the rest timer`() {
        policy.start()

        assertFalse(policy.onSample(nowMs = 10_000L))
        assertFalse(policy.isSleeping)
    }

    @Test
    fun `the policy asks to sleep exactly at the rest timeout`() {
        policy.start()
        policy.onSample(nowMs = 10_000L)

        assertFalse(policy.onSample(nowMs = 10_999L))
        assertTrue(policy.onSample(nowMs = 11_000L))
        assertTrue(policy.isSleeping)
    }

    @Test
    fun `a detected step resets the rest timer`() {
        policy.start()
        policy.onSample(nowMs = 10_000L)

        policy.onStep(nowMs = 10_800L)

        assertFalse(policy.onSample(nowMs = 11_500L))
        assertFalse(policy.isSleeping)
    }

    @Test
    fun `a significant motion trigger wakes the policy and restarts the timer`() {
        policy.start()
        policy.onSample(nowMs = 10_000L)
        policy.onSample(nowMs = 11_000L)
        assertTrue(policy.isSleeping)

        policy.onMotionTrigger(nowMs = 20_000L)

        assertFalse(policy.isSleeping)
        assertFalse(policy.onSample(nowMs = 20_500L))
        assertTrue(policy.onSample(nowMs = 21_000L))
    }

    @Test
    fun `samples while sleeping keep reporting sleep`() {
        policy.start()
        policy.onSample(nowMs = 0L)

        assertTrue(policy.onSample(nowMs = 5_000L))
        assertTrue(policy.onSample(nowMs = 6_000L))
        assertTrue(policy.isSleeping)
    }

    @Test
    fun `stop and start reset the sleeping state`() {
        policy.start()
        policy.onSample(nowMs = 0L)
        policy.onSample(nowMs = 2_000L)
        assertTrue(policy.isSleeping)

        policy.stop()
        assertFalse(policy.isSleeping)
        policy.start()
        assertFalse(policy.onSample(nowMs = 10_000L))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a non-positive rest timeout is rejected`() {
        AccelerometerPowerPolicy(restTimeoutMs = 0L)
    }
}
