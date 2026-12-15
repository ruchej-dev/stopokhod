package com.stopokhod.app.core.sensor

import android.hardware.Sensor
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RestingAccelerometerSourceTest {
    private val gateway = FakeSensorGateway(present = setOf(Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_SIGNIFICANT_MOTION))
    private val output =
        object : StepOutput {
            val steps = mutableListOf<Int>()

            override fun onRawCounter(raw: Float) = Unit

            override fun onSteps(delta: Int) {
                steps += delta
            }
        }
    private val timeoutMs = AccelerometerPowerPolicy.DEFAULT_REST_TIMEOUT_MS

    private fun source() =
        RestingAccelerometerSource(
            gateway = gateway,
            handler = null,
            sensitivity = Sensitivity.Default,
            output = output,
        )

    private fun nanos(ms: Long): Long = ms * 1_000_000L

    private fun restSample(ms: Long) {
        gateway.emit(Sensor.TYPE_ACCELEROMETER, nanos(ms), 0f, 0f, 9.81f)
    }

    private fun walkingPair(peakMs: Long): Long {
        gateway.emit(Sensor.TYPE_ACCELEROMETER, nanos(peakMs), 0f, 0f, 15f)
        gateway.emit(Sensor.TYPE_ACCELEROMETER, nanos(peakMs + 100L), 0f, 0f, 9.81f)
        return peakMs + 100L
    }

    @Test
    fun `the source reports itself as accelerometer`() {
        assertEquals(StepSourceType.ACCELEROMETER, source().type)
    }

    @Test
    fun `after a long rest the accelerometer is replaced by significant motion`() {
        val source = source()
        assertTrue(source.start())
        assertTrue(gateway.isRegistered(Sensor.TYPE_ACCELEROMETER))

        restSample(1_000L)
        restSample(1_000L + timeoutMs)

        assertFalse(gateway.isRegistered(Sensor.TYPE_ACCELEROMETER))
        assertTrue(gateway.isRegistered(Sensor.TYPE_SIGNIFICANT_MOTION))
    }

    @Test
    fun `a significant motion event wakes the accelerometer again`() {
        val source = source()
        source.start()
        restSample(1_000L)
        restSample(1_000L + timeoutMs)
        assertTrue(gateway.isRegistered(Sensor.TYPE_SIGNIFICANT_MOTION))

        gateway.emit(Sensor.TYPE_SIGNIFICANT_MOTION, nanos(1_000L + timeoutMs + 500L), 1f)

        assertFalse(gateway.isRegistered(Sensor.TYPE_SIGNIFICANT_MOTION))
        assertTrue(gateway.isRegistered(Sensor.TYPE_ACCELEROMETER))
    }

    @Test
    fun `detected steps keep the accelerometer awake`() {
        val source = source()
        source.start()
        val first = walkingPair(1_000L)
        assertEquals(listOf(1), output.steps)

        val second = walkingPair(first + timeoutMs / 2)
        val third = walkingPair(second + timeoutMs / 2)

        assertEquals(listOf(1, 1, 1), output.steps)
        assertTrue(gateway.isRegistered(Sensor.TYPE_ACCELEROMETER))
        assertFalse(gateway.isRegistered(Sensor.TYPE_SIGNIFICANT_MOTION))
        assertTrue(third > second)
    }

    @Test
    fun `a failing motion registration keeps the accelerometer awake`() {
        val source = source()
        gateway.failForType = Sensor.TYPE_SIGNIFICANT_MOTION
        source.start()

        restSample(1_000L)
        restSample(1_000L + timeoutMs)

        assertTrue(gateway.isRegistered(Sensor.TYPE_ACCELEROMETER))
        assertFalse(gateway.isRegistered(Sensor.TYPE_SIGNIFICANT_MOTION))
    }

    @Test
    fun `stop unregisters the active sensor`() {
        val source = source()
        source.start()
        restSample(1_000L)
        restSample(1_000L + timeoutMs)

        source.stop()

        assertTrue(gateway.registrations.isEmpty())
    }

    @Test
    fun `a failed start leaves the source stopped`() {
        val source = source()
        gateway.failForType = Sensor.TYPE_ACCELEROMETER

        assertFalse(source.start())

        source.stop()
        assertTrue(gateway.registrations.isEmpty())
    }
}
