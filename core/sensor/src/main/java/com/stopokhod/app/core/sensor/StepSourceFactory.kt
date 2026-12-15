package com.stopokhod.app.core.sensor

import android.os.Handler
import com.stopokhod.app.core.model.Sensitivity

/**
 * Picks the best usable step source for this device.
 *
 * The `when` over source types lives only here; the service just starts what it gets
 * (docs/REFACTOR_PLAN.md R3.3).
 */
class StepSourceFactory
    internal constructor(
        private val capabilities: DeviceCapabilities,
        private val gateway: SensorGateway,
    ) {
        /** Returns null when the device has no step counter, detector or accelerometer. */
        fun create(
            sensitivity: Sensitivity,
            handler: Handler?,
            output: StepOutput,
        ): StepSource? =
            when {
                capabilities.hasStepCounter -> {
                    StepCounterSource(gateway, handler, output)
                }

                capabilities.hasStepDetector -> {
                    StepDetectorSource(gateway, handler, output)
                }

                capabilities.hasSignificantMotion && capabilities.hasAccelerometer -> {
                    RestingAccelerometerSource(gateway, handler, sensitivity, output)
                }

                capabilities.hasAccelerometer -> {
                    AccelerometerSource(gateway, handler, sensitivity, output)
                }

                else -> {
                    null
                }
            }
    }
