package com.stopokhod.app.core.sensor

import com.stopokhod.app.core.model.StepSourceType

/**
 * Strategy for one kind of step sensor.
 *
 * The service knows nothing about sensor types: it asks [StepSourceFactory] for a source, starts
 * it and forwards what the source reports through [StepOutput].
 */
interface StepSource {
    val type: StepSourceType

    /** Registers the sensor listener; false when the sensor is not usable right now. */
    fun start(): Boolean

    fun stop()

    /** Handles one sensor sample; timestamps are nanoseconds as reported by the platform. */
    fun onSensorEvent(
        timestampNanos: Long,
        values: FloatArray,
    )
}
