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
    /** RMS dynamic acceleration (m/s²) measured by the accelerometer in the sample interval. */
    val motionMps2: Float = 0f,
    /** Peak absolute dynamic acceleration (m/s²) in the sample interval (R8.5). */
    val peakMotionMps2: Float = 0f,
    /** Number of acceleration peaks above the peak threshold in the interval (R8.5). */
    val motionPeakCount: Int = 0,
    /** Peak horizontal/lateral acceleration estimate when linear/rotation sensors are present (R8.5). */
    val lateralPeakMps2: Float = 0f,
    /** Number of raw accelerometer readings aggregated into this sample interval. */
    val motionSampleCount: Int = 0,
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

    /** Clamps a measured or entered lap length into [LapLengthRange]. */
    fun clampLapLength(raw: Float): Float =
        if (raw.isFinite()) raw.coerceIn(LapLengthRange) else DEFAULT_LAP_LENGTH_METERS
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

/** User-editable limits of a saved workout session. */
object WorkoutSessionSpec {
    const val NAME_MAX_LENGTH = 60

    /** Trims and truncates a user-entered name; blank input clears the name. */
    fun normalizeName(raw: String): String? = raw.trim().take(NAME_MAX_LENGTH).ifBlank { null }
}

/**
 * A finished workout session stored in history.
 *
 * Distance is estimated from steps and the step length that was active during the session (no GPS
 * in this version); the stored [stepLengthCm] keeps the estimate reproducible even if the setting
 * changes later.
 */
data class WorkoutSession(
    val id: Long = 0,
    val name: String? = null,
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
    /** Automatic stops (dwell within a small radius) detected in the route (R8.3). */
    val stops: List<RouteStop> = emptyList(),
    /** Transport inferred from steps, motion and speed; independent of [kind] (R8.2). */
    val routeTransport: RouteTransport = RouteTransport.UNKNOWN,
    val routeTransportConfidence: Float = 0f,
    /** True when accelerometer motion samples were available to validate GPS movement. */
    val motionValidated: Boolean = false,
    /** GPS route distance supported by accelerometer motion, in metres (R8.1). */
    val motionConfirmedDistanceMeters: Float = 0f,
    /** GPS route distance contradicted by accelerometer rest, in metres (R8.1). */
    val motionUnconfirmedDistanceMeters: Float = 0f,
    /** Missing-GPS duration confirmed by accelerometer motion, in milliseconds. */
    val motionGapConfirmedMs: Long = 0L,
    /** Missing-GPS duration with accelerometer rest, in milliseconds. */
    val motionGapUnconfirmedMs: Long = 0L,
    /** Set when the session was moved to the trash; null for an active history entry. */
    val deletedAtEpochMs: Long? = null,
) {
    val lapsCount: Int get() = laps.size
}
