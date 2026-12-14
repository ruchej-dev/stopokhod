package com.stopokhod.app.core.sensor

import android.hardware.Sensor
import android.hardware.SensorManager
import com.stopokhod.app.core.model.StepSourceType

/** What this particular device can do; detected once at process start. */
data class DeviceCapabilities(
    val hasStepCounter: Boolean,
    val hasStepDetector: Boolean,
    val hasAccelerometer: Boolean,
    val hasSignificantMotion: Boolean,
    val hasGyroscope: Boolean,
    val hasHeartRate: Boolean,
    val stepSensorName: String?,
    val stepSensorVendor: String?,
) {
    val bestSource: StepSourceType
        get() =
            when {
                hasStepCounter -> StepSourceType.STEP_COUNTER
                hasStepDetector -> StepSourceType.STEP_DETECTOR
                hasAccelerometer -> StepSourceType.ACCELEROMETER
                else -> StepSourceType.NONE
            }

    val hasAnySource: Boolean get() = bestSource != StepSourceType.NONE

    companion object {
        fun from(sensorManager: SensorManager): DeviceCapabilities {
            fun sensor(type: Int): Sensor? = sensorManager.getDefaultSensor(type)

            val counter = sensor(Sensor.TYPE_STEP_COUNTER)
            return DeviceCapabilities(
                hasStepCounter = counter != null,
                hasStepDetector = sensor(Sensor.TYPE_STEP_DETECTOR) != null,
                hasAccelerometer = sensor(Sensor.TYPE_ACCELEROMETER) != null,
                hasSignificantMotion = sensor(Sensor.TYPE_SIGNIFICANT_MOTION) != null,
                hasGyroscope = sensor(Sensor.TYPE_GYROSCOPE) != null,
                hasHeartRate = sensor(Sensor.TYPE_HEART_RATE) != null,
                stepSensorName = counter?.name,
                stepSensorVendor = counter?.vendor,
            )
        }
    }
}
