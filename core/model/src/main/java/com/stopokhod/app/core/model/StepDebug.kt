package com.stopokhod.app.core.model

/** Kind of a recorded step debug event. */
enum class StepDebugEventKind {
    /** Raw cumulative `TYPE_STEP_COUNTER` value delivered by the sensor. */
    RAW_COUNTER,

    /** A ready-made step increment from the step detector or the accelerometer. */
    STEP_DELTA,

    /** Periodic maximum accelerometer deviation from gravity, used to prove the phone lay still. */
    MOTION,
}

/**
 * One row of the on-device step debug report.
 *
 * [timestampMs] is wall-clock epoch milliseconds; [raw] is present for [StepDebugEventKind.RAW_COUNTER],
 * [motion] is the latest gravity-normalized accelerometer deviation in m/s² when the event arrived.
 */
data class StepDebugEvent(
    val timestampMs: Long,
    val kind: StepDebugEventKind,
    val raw: Float?,
    val delta: Int,
    val todaySteps: Int,
    val motion: Float?,
) {
    companion object {
        /** Motion at or below this deviation (m/s²) is treated as "the phone is lying still". */
        const val QUIET_MOTION_DEVIATION = 0.2f
    }
}

/** Live summary of the current step debug recording session, shown on the secret Debug screen. */
data class StepDebugState(
    val enabled: Boolean = false,
    val loaded: Boolean = false,
    val startedAtMs: Long? = null,
    val eventsCount: Int = 0,
    val stepsAdded: Int = 0,
    val stationarySteps: Int = 0,
    val motionEvents: Int = 0,
    val rawStart: Float? = null,
    val rawLast: Float? = null,
    val todaySteps: Int = 0,
    val lastEventAtMs: Long? = null,
)
