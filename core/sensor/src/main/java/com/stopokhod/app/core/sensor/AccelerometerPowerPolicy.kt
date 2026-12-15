package com.stopokhod.app.core.sensor

/**
 * Decides when the software step detector can stop sampling the accelerometer and wait for a
 * one-shot significant motion event instead (docs/REFACTOR_PLAN.md R6.8).
 *
 * Pure state machine: all times are caller-provided monotonic milliseconds (sensor event
 * timestamps), so the policy is unit-tested without Android. While active, the accelerometer
 * keeps sampling; after [restTimeoutMs] without a detected step the policy asks to sleep; a
 * significant motion event wakes it up again.
 */
class AccelerometerPowerPolicy(
    private val restTimeoutMs: Long = DEFAULT_REST_TIMEOUT_MS,
) {
    init {
        require(restTimeoutMs > 0) { "The rest timeout must be positive, was $restTimeoutMs" }
    }

    var isSleeping: Boolean = false
        private set

    private var lastActivityMs: Long? = null

    /** Arms the policy for a fresh listening session. */
    fun start() {
        isSleeping = false
        lastActivityMs = null
    }

    fun stop() {
        isSleeping = false
        lastActivityMs = null
    }

    /**
     * Registers one accelerometer sample at [nowMs]; returns true once the device has been still
     * long enough and the source should switch to significant motion.
     */
    fun onSample(nowMs: Long): Boolean {
        if (isSleeping) return true
        val last = lastActivityMs
        if (last == null) {
            lastActivityMs = nowMs
            return false
        }
        if (nowMs - last >= restTimeoutMs) {
            isSleeping = true
            return true
        }
        return false
    }

    /** A detected step keeps the accelerometer awake. */
    fun onStep(nowMs: Long) {
        lastActivityMs = nowMs
    }

    /** A significant motion event wakes the source up and restarts the rest timer. */
    fun onMotionTrigger(nowMs: Long) {
        isSleeping = false
        lastActivityMs = nowMs
    }

    companion object {
        /** Two minutes without a step: the accelerometer can sleep until motion resumes. */
        const val DEFAULT_REST_TIMEOUT_MS = 120_000L
    }
}
