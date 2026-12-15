package com.stopokhod.app.core.model

/**
 * One step inside a workout lap.
 *
 * [index] is 1-based: users see "Lap 1", not "Lap 0". [averageSpeedKmh] is derived from the lap
 * distance and active duration, so the UI never divides anything.
 */
data class WorkoutLap(
    val index: Int,
    val durationMs: Long,
    val steps: Int,
    val distanceMeters: Float,
    val averageSpeedKmh: Float,
)

/**
 * One point of the distance/speed chart recorded during a workout.
 *
 * [elapsedMs] is active time (pauses excluded), matching [WorkoutSession.activeDurationMs].
 */
data class WorkoutSample(
    val elapsedMs: Long,
    val distanceMeters: Float,
    val speedKmh: Float,
    val steps: Int,
)

/** Kind of a workout session: free walk/run or a lap-based stadium session. */
enum class WorkoutKind {
    /** Distance is estimated from steps; laps are manual splits only. */
    FREE,

    /** Distance comes from completed laps of a known length; auto lap is optional. */
    LAPS,
}

/**
 * Input limits and defaults of a workout plan, shared by the UI validation and the engine.
 */
object WorkoutPlanSpec {
    const val DEFAULT_LAP_LENGTH_METERS = 400f

    val LapLengthRange = 50f..999f

    const val DEFAULT_GOAL_LAPS = 10

    val GoalLapsRange = 1..999
}

/** What the user chose before starting a session. */
data class WorkoutPlan(
    val kind: WorkoutKind = WorkoutKind.FREE,
    val lapLengthMeters: Float? = null,
    val autoLap: Boolean = false,
    val goalLaps: Int? = null,
    /** Record GPS route points while the session is active (requires location permission). */
    val recordRoute: Boolean = false,
    /** In a FREE workout use GPS distance and speed instead of step-based estimates. */
    val useGpsDistance: Boolean = false,
)

/**
 * A finished workout session stored in history.
 *
 * Distance is estimated from steps and the step length that was active during the session (no GPS
 * in this version); the stored [stepLengthCm] keeps the estimate reproducible even if the setting
 * changes later.
 */
data class WorkoutSession(
    val id: Long = 0,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long,
    val activeDurationMs: Long,
    val steps: Int,
    val distanceMeters: Float,
    val averageSpeedKmh: Float,
    val maxSpeedKmh: Float,
    val stepLengthCm: Float,
    val source: StepSourceType?,
    val kind: WorkoutKind = WorkoutKind.FREE,
    val lapLengthMeters: Float? = null,
    val goalLaps: Int? = null,
    val usesGpsDistance: Boolean = false,
    val route: List<RoutePoint> = emptyList(),
    val laps: List<WorkoutLap> = emptyList(),
    val samples: List<WorkoutSample> = emptyList(),
) {
    val lapsCount: Int get() = laps.size
}
