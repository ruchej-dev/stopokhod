package com.stopokhod.app.core.sensor

import android.hardware.Sensor
import android.hardware.SensorManager
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StepSourceFactoryTest {
    private val output =
        object : StepOutput {
            val rawValues = mutableListOf<Float>()
            val steps = mutableListOf<Int>()

            override fun onRawCounter(raw: Float) {
                rawValues += raw
            }

            override fun onSteps(delta: Int) {
                steps += delta
            }
        }

    private fun capabilities(
        counter: Boolean = false,
        detector: Boolean = false,
        accelerometer: Boolean = false,
        significantMotion: Boolean = false,
    ): DeviceCapabilities =
        DeviceCapabilities(
            hasStepCounter = counter,
            hasStepDetector = detector,
            hasAccelerometer = accelerometer,
            hasSignificantMotion = significantMotion,
            hasGyroscope = false,
            hasHeartRate = false,
            stepSensorName = null,
            stepSensorVendor = null,
        )

    @Test
    fun `factory prefers the step counter over every other source`() {
        val capabilities = capabilities(counter = true, detector = true, accelerometer = true)
        val gateway = FakeSensorGateway(present = setOf(Sensor.TYPE_STEP_COUNTER, Sensor.TYPE_STEP_DETECTOR))

        val source = StepSourceFactory(capabilities, gateway).create(Sensitivity.Default, null, output)

        assertEquals(StepSourceType.STEP_COUNTER, source?.type)
    }

    @Test
    fun `factory falls back to the detector and then to the accelerometer`() {
        val detector =
            StepSourceFactory(capabilities(detector = true, accelerometer = true), FakeSensorGateway())
                .create(Sensitivity.Default, null, output)
        val accelerometer =
            StepSourceFactory(capabilities(accelerometer = true), FakeSensorGateway())
                .create(Sensitivity.Default, null, output)

        assertEquals(StepSourceType.STEP_DETECTOR, detector?.type)
        assertEquals(StepSourceType.ACCELEROMETER, accelerometer?.type)
    }

    @Test
    fun `factory uses the resting accelerometer when significant motion is available`() {
        val gateway = FakeSensorGateway(present = setOf(Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_SIGNIFICANT_MOTION))
        val source =
            StepSourceFactory(capabilities(accelerometer = true, significantMotion = true), gateway)
                .create(Sensitivity.Default, null, output)

        assertEquals(StepSourceType.ACCELEROMETER, source?.type)
        assertTrue(source?.start() == true)
        assertEquals(Sensor.TYPE_ACCELEROMETER, gateway.registrations.single().sensorType)
    }

    @Test
    fun `factory returns null when the device has no usable sensor`() {
        val source = StepSourceFactory(capabilities(), FakeSensorGateway()).create(Sensitivity.Default, null, output)

        assertNull(source)
    }

    @Test
    fun `step counter source registers with the step counter sensor and forwards raw values`() {
        val gateway = FakeSensorGateway()
        val source = StepCounterSource(gateway, null, output)

        assertTrue(source.start())
        assertEquals(Sensor.TYPE_STEP_COUNTER, gateway.registrations.single().sensorType)
        assertEquals(SensorManager.SENSOR_DELAY_NORMAL, gateway.registrations.single().samplingPeriodUs)

        source.onSensorEvent(timestampNanos = 1_000L, values = floatArrayOf(1_234f))

        assertEquals(listOf(1_234f), output.rawValues)
        source.stop()
        assertTrue(gateway.registrations.isEmpty())
    }

    @Test
    fun `step detector source reports one step per positive event`() {
        val gateway = FakeSensorGateway()
        val source = StepDetectorSource(gateway, null, output)
        assertTrue(source.start())

        source.onSensorEvent(1_000L, floatArrayOf(0f))
        source.onSensorEvent(2_000L, floatArrayOf(1f))

        assertEquals(listOf(1), output.steps)
    }

    @Test
    fun `accelerometer source turns a peak and a rest into one step`() {
        val gateway = FakeSensorGateway()
        val source = AccelerometerSource(gateway, null, Sensitivity.Default, output)
        assertTrue(source.start())
        assertEquals(Sensor.TYPE_ACCELEROMETER, gateway.registrations.single().sensorType)

        val firstSampleNanos = 1_000_000_000L
        source.onSensorEvent(firstSampleNanos, floatArrayOf(0f, 0f, 15f))
        assertTrue(output.steps.isEmpty())
        source.onSensorEvent(firstSampleNanos + 100_000_000L, floatArrayOf(0f, 0f, 9.81f))

        assertEquals(listOf(1), output.steps)
    }

    @Test
    fun `start reports registration failures and stop is safe after a failed start`() {
        val gateway = FakeSensorGateway().apply { registerResult = false }
        val source = StepCounterSource(gateway, null, output)

        assertFalse(source.start())
        source.stop()
        assertTrue(gateway.registrations.isEmpty())
    }

    @Test
    fun `capabilities pick the best source and leave it null without sensors`() {
        val full =
            DeviceCapabilities.from(
                FakeSensorGateway(
                    present = setOf(Sensor.TYPE_STEP_COUNTER, Sensor.TYPE_STEP_DETECTOR),
                ),
            )
        val empty = DeviceCapabilities.from(FakeSensorGateway())

        assertNotNull(full.bestSource)
        assertEquals(StepSourceType.STEP_COUNTER, full.bestSource)
        assertTrue(full.hasAnySource)
        assertNull(empty.bestSource)
        assertFalse(empty.hasAnySource)
    }
}
