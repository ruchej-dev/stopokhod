package com.stopokhod.app.core.sensor

import android.hardware.Sensor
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
    /** The best available source, or null when the device has no useful sensor at all. */
    val bestSource: StepSourceType?
        get() =
            when {
                hasStepCounter -> StepSourceType.STEP_COUNTER
                hasStepDetector -> StepSourceType.STEP_DETECTOR
                hasAccelerometer -> StepSourceType.ACCELEROMETER
                else -> null
            }

    val hasAnySource: Boolean get() = bestSource != null

    companion object {
        fun from(gateway: SensorGateway): DeviceCapabilities =
            DeviceCapabilities(
                hasStepCounter = gateway.hasSensor(Sensor.TYPE_STEP_COUNTER),
                hasStepDetector = gateway.hasSensor(Sensor.TYPE_STEP_DETECTOR),
                hasAccelerometer = gateway.hasSensor(Sensor.TYPE_ACCELEROMETER),
                hasSignificantMotion = gateway.hasSensor(Sensor.TYPE_SIGNIFICANT_MOTION),
                hasGyroscope = gateway.hasSensor(Sensor.TYPE_GYROSCOPE),
                hasHeartRate = gateway.hasSensor(Sensor.TYPE_HEART_RATE),
                stepSensorName = gateway.sensorName(Sensor.TYPE_STEP_COUNTER),
                stepSensorVendor = gateway.sensorVendor(Sensor.TYPE_STEP_COUNTER),
            )
    }
}
