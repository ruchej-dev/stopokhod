package com.stopokhod.app.core.sensor

import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Handler
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepSourceType

/**
 * Software step detector for devices without a hardware step sensor that also exposes a
 * significant motion sensor (docs/REFACTOR_PLAN.md R6.8).
 *
 * It samples the accelerometer normally, but after [AccelerometerPowerPolicy.DEFAULT_REST_TIMEOUT_MS]
 * without a detected step it unregisters the accelerometer and arms the one-shot significant
 * motion sensor instead. When the phone moves again, the significant motion event wakes the
 * accelerometer up. The active source type stays [StepSourceType.ACCELEROMETER] for the UI.
 */
internal class RestingAccelerometerSource(
    private val gateway: SensorGateway,
    private val handler: Handler?,
    sensitivity: Sensitivity,
    private val output: StepOutput,
    private val policy: AccelerometerPowerPolicy = AccelerometerPowerPolicy(),
) : StepSource {
    private val detector =
        AccelerometerStepDetector(
            threshold = sensitivity.accelThreshold(),
            minIntervalMs = sensitivity.minStepIntervalMs(),
        )

    private var running = false

    private val accelerometerListener =
        SensorListener { timestampNanos, values -> onAccelerometerSample(timestampNanos, values) }

    private val motionListener =
        SensorListener { timestampNanos, _ -> onSignificantMotion(timestampNanos) }

    override val type: StepSourceType = StepSourceType.ACCELEROMETER

    override fun start(): Boolean {
        policy.start()
        if (!registerAccelerometer()) return false
        running = true
        return true
    }

    override fun stop() {
        if (!running) return
        running = false
        gateway.unregister(accelerometerListener)
        gateway.unregister(motionListener)
        policy.stop()
    }

    override fun onSensorEvent(
        timestampNanos: Long,
        values: FloatArray,
    ) {
        if (values.isEmpty()) {
            onSignificantMotion(timestampNanos)
        } else {
            onAccelerometerSample(timestampNanos, values)
        }
    }

    private fun onAccelerometerSample(
        timestampNanos: Long,
        values: FloatArray,
    ) {
        if (!running || policy.isSleeping || values.size < 3) return
        val timestampMs = timestampNanos / NANOS_PER_MILLI
        val detected =
            detector.onSample(
                timestampMs = timestampMs,
                x = values[0],
                y = values[1],
                z = values[2],
            )
        if (detected) {
            policy.onStep(timestampMs)
            output.onSteps(1)
        }
        if (policy.onSample(timestampMs)) {
            gateway.unregister(accelerometerListener)
            if (!registerMotion()) {
                // No significant motion sensor usable right now: stay awake rather than go deaf.
                policy.onMotionTrigger(timestampMs)
                registerAccelerometer()
            }
        }
    }

    private fun onSignificantMotion(timestampNanos: Long) {
        if (!running || !policy.isSleeping) return
        gateway.unregister(motionListener)
        policy.onMotionTrigger(timestampNanos / NANOS_PER_MILLI)
        if (!registerAccelerometer()) {
            running = false
        }
    }

    private fun registerAccelerometer(): Boolean =
        gateway.register(
            accelerometerListener,
            Sensor.TYPE_ACCELEROMETER,
            ACCELEROMETER_PERIOD_US,
            handler,
        )

    private fun registerMotion(): Boolean =
        gateway.register(
            motionListener,
            Sensor.TYPE_SIGNIFICANT_MOTION,
            0,
            handler,
        )

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L

        /** ~50 Hz: the accelerometer needs frequent sampling, step sensors do not. */
        const val ACCELEROMETER_PERIOD_US = 20_000
    }
}
