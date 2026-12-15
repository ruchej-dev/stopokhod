package com.stopokhod.app.core.model

/**
 * Live state of the workout foreground service.
 *
 * One immutable state for the UI: values are already computed by [WorkoutEngine], so screens only
 * format them (docs/AGENTS.md §4 rule 3). [Failed] reuses [TrackingFailure] because the causes of
 * a refused start are the same: no permission or the system rejected the foreground service.
 */
sealed interface WorkoutState {
    data object Idle : WorkoutState

    data class Active(
        val elapsedMs: Long,
        val steps: Int,
        val distanceMeters: Float,
        val speedKmh: Float,
        val cadenceSpm: Int,
        val metersPerMinute: Float,
        val maxSpeedKmh: Float,
        val paused: Boolean,
        val laps: List<WorkoutLap>,
        val currentLapIndex: Int,
        val currentLapDurationMs: Long,
        val currentLapDistanceMeters: Float,
        val samples: List<WorkoutSample>,
        val kind: WorkoutKind,
        val lapLengthMeters: Float?,
        val autoLap: Boolean,
        val goalLaps: Int?,
        val goalReached: Boolean,
        val stepLengthCm: Float,
        val source: StepSourceType,
    ) : WorkoutState

    data class Failed(
        val reason: TrackingFailure,
    ) : WorkoutState
}

/** Live state of the step-counting run used by the step length calibration screen. */
sealed interface CalibrationRunState {
    data object Idle : CalibrationRunState

    data class Running(
        val steps: Int,
        val elapsedMs: Long,
    ) : CalibrationRunState

    /** Counting stopped; the calibration screen consumes the final count once. */
    data class Finished(
        val steps: Int,
        val elapsedMs: Long,
    ) : CalibrationRunState

    data class Failed(
        val reason: TrackingFailure,
    ) : CalibrationRunState
}
