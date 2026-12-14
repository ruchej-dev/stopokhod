package com.stopokhod.app.core.sensor

import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Handler
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepSourceType

/** Shared registration plumbing for sources that own one sensor listener. */
internal abstract class GatewayStepSource(
    private val gateway: SensorGateway,
    private val handler: Handler?,
    protected val output: StepOutput,
) : StepSource {
    private val listener = SensorListener { timestampNanos, values -> onSensorEvent(timestampNanos, values) }

    protected abstract val sensorType: Int

    protected abstract val samplingPeriodUs: Int

    override fun start(): Boolean = gateway.register(listener, sensorType, samplingPeriodUs, handler)

    override fun stop() = gateway.unregister(listener)
}

/** Cumulative hardware counter: the repository turns raw values into daily deltas. */
internal class StepCounterSource(
    gateway: SensorGateway,
    handler: Handler?,
    output: StepOutput,
) : GatewayStepSource(gateway, handler, output) {
    override val type: StepSourceType = StepSourceType.STEP_COUNTER

    override val sensorType: Int = Sensor.TYPE_STEP_COUNTER

    override val samplingPeriodUs: Int = SensorManager.SENSOR_DELAY_NORMAL

    override fun onSensorEvent(
        timestampNanos: Long,
        values: FloatArray,
    ) {
        if (values.isNotEmpty()) output.onRawCounter(values[0])
    }
}

/** One platform event per step. */
internal class StepDetectorSource(
    gateway: SensorGateway,
    handler: Handler?,
    output: StepOutput,
) : GatewayStepSource(gateway, handler, output) {
    override val type: StepSourceType = StepSourceType.STEP_DETECTOR

    override val sensorType: Int = Sensor.TYPE_STEP_DETECTOR

    override val samplingPeriodUs: Int = SensorManager.SENSOR_DELAY_NORMAL

    override fun onSensorEvent(
        timestampNanos: Long,
        values: FloatArray,
    ) {
        if (values.isNotEmpty() && values[0] > 0f) output.onSteps(1)
    }
}

/** Software step detection from acceleration; threshold and interval come from [sensitivity]. */
internal class AccelerometerSource(
    gateway: SensorGateway,
    handler: Handler?,
    sensitivity: Sensitivity,
    output: StepOutput,
) : GatewayStepSource(gateway, handler, output) {
    private val detector =
        AccelerometerStepDetector(
            threshold = sensitivity.accelThreshold(),
            minIntervalMs = sensitivity.minStepIntervalMs(),
        )

    override val type: StepSourceType = StepSourceType.ACCELEROMETER

    override val sensorType: Int = Sensor.TYPE_ACCELEROMETER

    override val samplingPeriodUs: Int = ACCELEROMETER_PERIOD_US

    override fun onSensorEvent(
        timestampNanos: Long,
        values: FloatArray,
    ) {
        if (values.size < 3) return
        val detected =
            detector.onSample(
                timestampMs = timestampNanos / NANOS_PER_MILLI,
                x = values[0],
                y = values[1],
                z = values[2],
            )
        if (detected) output.onSteps(1)
    }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L

        /** ~50 Hz: the accelerometer needs frequent sampling, step sensors do not. */
        const val ACCELEROMETER_PERIOD_US = 20_000
    }
}
