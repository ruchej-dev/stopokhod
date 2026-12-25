package com.stopokhod.app.core.workout

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.util.Log
import com.stopokhod.app.core.model.MotionReading
import kotlin.math.sqrt

/**
 * Source of accelerometer motion samples during a workout.
 *
 * An interface so [WorkoutSession] can be tested with a fake; the production adapter uses the
 * platform [SensorManager] and the same sensor [Handler] thread as the step and location sources.
 */
interface AccelerometerMonitor {
    /**
     * Starts sampling on [handler]; returns false when the device has no accelerometer or the
     * registration is rejected. [highFrequency] selects 50 Hz instead of the default 10 Hz.
     * [onSample] receives dynamic acceleration and, when available, linear/lateral estimates.
     */
    fun start(
        handler: Handler,
        highFrequency: Boolean,
        onSample: (MotionReading) -> Unit,
    ): Boolean

    fun stop()
}

/** Platform accelerometer adapter; reports motion aggregates only while a workout is active. */
@Suppress("TooGenericExceptionCaught")
internal class AndroidAccelerometerMonitor(
    context: Context,
) : AccelerometerMonitor {
    private val sensorManager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private var listeners: List<SensorEventListener> = emptyList()
    private var onSample: ((MotionReading) -> Unit)? = null
    private var latestLinearMps2: Float? = null
    private var latestLateralMps2: Float? = null
    private var linearVector = FloatArray(3)
    private var rotationMatrix = FloatArray(9)
    private var hasRotation = false
    private var hasLinear = false

    override fun start(
        handler: Handler,
        highFrequency: Boolean,
        onSample: (MotionReading) -> Unit,
    ): Boolean {
        if (listeners.isNotEmpty()) return true
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (accelerometer == null) {
            Log.w(TAG, "No accelerometer; workout motion samples are disabled")
            return false
        }
        val periodUs = if (highFrequency) HIGH_FREQUENCY_PERIOD_US else NORMAL_PERIOD_US
        this.onSample = onSample
        latestLinearMps2 = null
        latestLateralMps2 = null
        hasLinear = false
        hasRotation = false
        val registered = mutableListOf<SensorEventListener>()
        val accelerometerListener =
            object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val values = event.values
                    if (values.size < 3) return
                    val magnitude = sqrt(values[0] * values[0] + values[1] * values[1] + values[2] * values[2])
                    this@AndroidAccelerometerMonitor.onSample?.invoke(
                        MotionReading(
                            dynamicMps2 = magnitude - GRAVITY_MPS2,
                            linearMps2 = latestLinearMps2,
                            lateralMps2 = latestLateralMps2,
                        ),
                    )
                }

                override fun onAccuracyChanged(
                    sensor: Sensor?,
                    accuracy: Int,
                ) = Unit
            }
        if (!register(accelerometer, accelerometerListener, periodUs, handler)) {
            Log.w(TAG, "Cannot register the accelerometer listener")
            return false
        }
        registered += accelerometerListener
        val linear = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
        if (linear != null) {
            val linearListener =
                object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        val values = event.values
                        if (values.size < 3) return
                        hasLinear = true
                        linearVector[0] = values[0]
                        linearVector[1] = values[1]
                        linearVector[2] = values[2]
                        latestLinearMps2 = sqrt(values[0] * values[0] + values[1] * values[1] + values[2] * values[2])
                        latestLateralMps2 = horizontalLinearMagnitude()
                    }

                    override fun onAccuracyChanged(
                        sensor: Sensor?,
                        accuracy: Int,
                    ) = Unit
                }
            if (register(linear, linearListener, periodUs, handler)) {
                registered += linearListener
            }
        }
        val rotation = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (rotation != null) {
            val rotationListener =
                object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        val values = event.values
                        if (values.size < 3) return
                        val vector =
                            if (values.size >= 4) {
                                floatArrayOf(values[0], values[1], values[2], values[3])
                            } else {
                                // Heading-only rotation vector has no scalar component.
                                floatArrayOf(values[0], values[1], values[2], 0f)
                            }
                        try {
                            SensorManager.getRotationMatrixFromVector(rotationMatrix, vector)
                            hasRotation = true
                            if (hasLinear) latestLateralMps2 = horizontalLinearMagnitude()
                        } catch (e: IllegalArgumentException) {
                            Log.w(TAG, "Cannot convert the rotation vector", e)
                        }
                    }

                    override fun onAccuracyChanged(
                        sensor: Sensor?,
                        accuracy: Int,
                    ) = Unit
                }
            if (register(rotation, rotationListener, periodUs, handler)) {
                registered += rotationListener
            }
        }
        listeners = registered
        return registered.isNotEmpty()
    }

    private fun horizontalLinearMagnitude(): Float {
        val x = linearVector[0]
        val y = linearVector[1]
        val z = linearVector[2]
        if (!hasRotation) return sqrt(x * x + y * y)
        val worldX = rotationMatrix[0] * x + rotationMatrix[1] * y + rotationMatrix[2] * z
        val worldY = rotationMatrix[3] * x + rotationMatrix[4] * y + rotationMatrix[5] * z
        return sqrt(worldX * worldX + worldY * worldY)
    }

    private fun register(
        sensor: Sensor,
        listener: SensorEventListener,
        periodUs: Int,
        handler: Handler,
    ): Boolean =
        try {
            sensorManager.registerListener(listener, sensor, periodUs, handler)
        } catch (e: Exception) {
            Log.w(TAG, "Cannot register the ${sensor.type} listener", e)
            false
        }

    override fun stop() {
        if (listeners.isEmpty()) return
        val current = listeners
        listeners = emptyList()
        onSample = null
        hasLinear = false
        hasRotation = false
        current.forEach { listener ->
            try {
                sensorManager.unregisterListener(listener)
            } catch (e: Exception) {
                Log.w(TAG, "Cannot unregister the accelerometer listener", e)
            }
        }
    }

    private companion object {
        const val TAG = "AccelerometerMonitor"
        const val GRAVITY_MPS2 = 9.80665f

        /** ~10 Hz: enough to measure motion energy without draining the battery during a workout. */
        const val NORMAL_PERIOD_US = 100_000

        /** 50 Hz opt-in mode for sharper peaks; uses noticeably more battery (R8.5). */
        const val HIGH_FREQUENCY_PERIOD_US = 20_000
    }
}
