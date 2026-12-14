package com.stopokhod.app.core.sensor

/**
 * Receives readings produced by a [StepSource].
 *
 * Implemented by the tracking service, which routes raw counter values to the repository and
 * batches single steps from the detector or the accelerometer.
 */
interface StepOutput {
    fun onRawCounter(raw: Float)

    fun onSteps(delta: Int)
}
