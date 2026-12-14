package com.stopokhod.app.core.sensor

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler

/** One sensor sample delivered off the main thread. */
fun interface SensorListener {
    fun onSensorChanged(
        timestampNanos: Long,
        values: FloatArray,
    )
}

/**
 * Adapter around [SensorManager] so step sources can be unit-tested with a fake.
 *
 * All methods except [sensorName] and [sensorVendor] are called from the sensor thread; the
 * implementation must deliver callbacks on [handler] and must not touch the main thread
 * (docs/AUDIT.md O1).
 */
interface SensorGateway {
    fun hasSensor(sensorType: Int): Boolean

    fun sensorName(sensorType: Int): String?

    fun sensorVendor(sensorType: Int): String?

    /** Registers [listener] for [sensorType]; false when the sensor is not available. */
    fun register(
        listener: SensorListener,
        sensorType: Int,
        samplingPeriodUs: Int,
        handler: Handler?,
    ): Boolean

    fun unregister(listener: SensorListener)
}

/** Production gateway backed by the platform sensor service. */
internal class AndroidSensorGateway(
    context: android.content.Context,
) : SensorGateway {
    private val sensorManager = context.getSystemService(android.content.Context.SENSOR_SERVICE) as SensorManager
    private val listeners = mutableMapOf<SensorListener, SensorEventListener>()

    override fun hasSensor(sensorType: Int): Boolean = sensorManager.getDefaultSensor(sensorType) != null

    override fun sensorName(sensorType: Int): String? = sensorManager.getDefaultSensor(sensorType)?.name

    override fun sensorVendor(sensorType: Int): String? = sensorManager.getDefaultSensor(sensorType)?.vendor

    override fun register(
        listener: SensorListener,
        sensorType: Int,
        samplingPeriodUs: Int,
        handler: Handler?,
    ): Boolean {
        val sensor = sensorManager.getDefaultSensor(sensorType) ?: return false
        val adapter =
            object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    listener.onSensorChanged(event.timestamp, event.values)
                }

                override fun onAccuracyChanged(
                    sensor: Sensor?,
                    accuracy: Int,
                ) = Unit
            }
        listeners[listener] = adapter
        val registered =
            if (handler == null) {
                sensorManager.registerListener(adapter, sensor, samplingPeriodUs)
            } else {
                sensorManager.registerListener(adapter, sensor, samplingPeriodUs, handler)
            }
        if (!registered) listeners.remove(listener)
        return registered
    }

    override fun unregister(listener: SensorListener) {
        val adapter = listeners.remove(listener) ?: return
        sensorManager.unregisterListener(adapter)
    }
}
