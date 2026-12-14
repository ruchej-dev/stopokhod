package com.stopokhod.app.core.sensor

import kotlin.math.sqrt

/**
 * Counts steps from the accelerometer when the device has no hardware step counter.
 *
 * The algorithm estimates the gravity component with a low-pass filter, derives the dynamic
 * acceleration and detects a peak above the threshold with hysteresis and a guard interval.
 * Threshold and interval come from the sensitivity setting (see
 * [com.stopokhod.app.core.model.Sensitivity]).
 *
 * Pure Kotlin without Android dependencies, covered by unit tests.
 */
class AccelerometerStepDetector(
    private val threshold: Float,
    private val minIntervalMs: Long,
    private val gravityAlpha: Float = 0.1f,
) {
    private var gravity = GRAVITY
    private var lastStepMs: Long? = null
    private var armed = false

    /** Returns true when a step is detected on this sample. */
    fun onSample(
        timestampMs: Long,
        x: Float,
        y: Float,
        z: Float,
    ): Boolean {
        val magnitude = sqrt(x * x + y * y + z * z)
        gravity += (magnitude - gravity) * gravityAlpha
        val dynamic = magnitude - gravity

        if (!armed) {
            if (dynamic > threshold) armed = true
            return false
        }

        // The peak is over and the signal is back to rest: record the step.
        if (dynamic < threshold * 0.5f) {
            armed = false
            val previous = lastStepMs
            if (previous == null || timestampMs - previous >= minIntervalMs) {
                lastStepMs = timestampMs
                return true
            }
        }
        return false
    }

    fun reset() {
        gravity = GRAVITY
        lastStepMs = null
        armed = false
    }

    private companion object {
        const val GRAVITY = 9.81f
    }
}
