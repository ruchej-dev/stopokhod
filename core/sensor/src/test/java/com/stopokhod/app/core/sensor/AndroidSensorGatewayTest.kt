package com.stopokhod.app.core.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowSensor

/** Platform adapter around SensorManager (docs/REFACTOR_PLAN.md R3.3). */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
)
class AndroidSensorGatewayTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val sensor =
        ShadowSensor.newInstance(Sensor.TYPE_STEP_COUNTER).also { sensor ->
            shadowOf(sensor).setName("Fake counter")
            shadowOf(sensorManager).addSensor(sensor)
        }
    private val gateway = AndroidSensorGateway(context)

    @Test
    fun `an added sensor is reported with its name and vendor`() {
        assertTrue(gateway.hasSensor(Sensor.TYPE_STEP_COUNTER))
        assertFalse(gateway.hasSensor(Sensor.TYPE_STEP_DETECTOR))
        assertEquals("Fake counter", gateway.sensorName(Sensor.TYPE_STEP_COUNTER))
        assertEquals(null, gateway.sensorVendor(Sensor.TYPE_STEP_COUNTER))
        assertEquals(null, gateway.sensorName(Sensor.TYPE_STEP_DETECTOR))
    }

    @Test
    fun `register forwards platform events with nanosecond timestamps and unregister removes them`() {
        val events = mutableListOf<Pair<Long, List<Float>>>()
        val listener =
            SensorListener { timestampNanos, values ->
                events += timestampNanos to values.toList()
            }

        assertTrue(gateway.register(listener, Sensor.TYPE_STEP_COUNTER, SensorManager.SENSOR_DELAY_NORMAL, null))
        assertTrue(shadowOf(sensorManager).listeners.isNotEmpty())

        val event =
            SensorEventBuilder
                .newBuilder(sensor, floatArrayOf(1_234f))
                .setTimestamp(9_000_000_000L)
                .build()
        shadowOf(sensorManager).sendSensorEventToListeners(event)

        assertEquals(listOf(9_000_000_000L to listOf(1_234f)), events)

        gateway.unregister(listener)
        assertTrue(shadowOf(sensorManager).listeners.isEmpty())
    }

    @Test
    fun `register returns false for a missing sensor`() {
        val listener = SensorListener { _, _ -> }

        assertFalse(gateway.register(listener, Sensor.TYPE_HEART_RATE, SensorManager.SENSOR_DELAY_NORMAL, null))
        gateway.unregister(listener)
    }
}
