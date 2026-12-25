package com.stopokhod.app.core.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Relation

/**
 * One saved workout session.
 *
 * Timestamps are wall-clock epoch milliseconds; [activeDurationMs] is the time the session was
 * actually running (pauses excluded). [sensorSource] stores the `StepSourceType` name so the
 * session stays reproducible even if the enum changes.
 */
@Entity(tableName = "workout_session")
internal data class WorkoutSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Optional user-given name; null means the UI shows the date and workout type. */
    val name: String? = null,
    @ColumnInfo(name = "started_at_ms") val startedAtMs: Long,
    @ColumnInfo(name = "ended_at_ms") val endedAtMs: Long,
    @ColumnInfo(name = "active_duration_ms") val activeDurationMs: Long,
    val steps: Int,
    @ColumnInfo(name = "distance_m") val distanceMeters: Float,
    @ColumnInfo(name = "average_speed_kmh") val averageSpeedKmh: Float,
    @ColumnInfo(name = "max_speed_kmh") val maxSpeedKmh: Float,
    @ColumnInfo(name = "step_length_cm") val stepLengthCm: Float,
    @ColumnInfo(name = "sensor_source") val sensorSource: String?,
    @ColumnInfo(name = "kind") val kind: String? = null,
    @ColumnInfo(name = "lap_length_m") val lapLengthMeters: Float? = null,
    @ColumnInfo(name = "goal_laps") val goalLaps: Int? = null,
    @ColumnInfo(name = "uses_gps_distance") val usesGpsDistance: Boolean? = null,
    @ColumnInfo(name = "route_transport") val routeTransport: String? = null,
    @ColumnInfo(name = "route_transport_confidence", defaultValue = "0") val routeTransportConfidence: Float = 0f,
    @ColumnInfo(name = "motion_validated", defaultValue = "0") val motionValidated: Boolean = false,
    @ColumnInfo(name = "motion_confirmed_distance_m", defaultValue = "0")
    val motionConfirmedDistanceMeters: Float = 0f,
    @ColumnInfo(name = "motion_unconfirmed_distance_m", defaultValue = "0")
    val motionUnconfirmedDistanceMeters: Float = 0f,
    @ColumnInfo(name = "motion_gap_confirmed_ms", defaultValue = "0") val motionGapConfirmedMs: Long = 0L,
    @ColumnInfo(name = "motion_gap_unconfirmed_ms", defaultValue = "0") val motionGapUnconfirmedMs: Long = 0L,
    /** Null while visible in history; set while the session sits in the trash. */
    @ColumnInfo(name = "deleted_at_ms") val deletedAtMs: Long? = null,
)

/** One lap of a workout session; [lapIndex] is 1-based. */
@Entity(tableName = "workout_lap", primaryKeys = ["session_id", "lap_index"])
internal data class WorkoutLapEntity(
    @ColumnInfo(name = "session_id") val sessionId: Long,
    @ColumnInfo(name = "lap_index") val lapIndex: Int,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    val steps: Int,
    @ColumnInfo(name = "distance_m") val distanceMeters: Float,
    @ColumnInfo(name = "average_speed_kmh") val averageSpeedKmh: Float,
)

/** One point of the distance/speed chart of a workout session. */
@Entity(tableName = "workout_sample", primaryKeys = ["session_id", "elapsed_ms"])
internal data class WorkoutSampleEntity(
    @ColumnInfo(name = "session_id") val sessionId: Long,
    @ColumnInfo(name = "elapsed_ms") val elapsedMs: Long,
    @ColumnInfo(name = "distance_m") val distanceMeters: Float,
    @ColumnInfo(name = "speed_kmh") val speedKmh: Float,
    val steps: Int,
    /** RMS dynamic acceleration (m/s²) in the sample interval; 0 for older recordings. */
    @ColumnInfo(name = "motion_mps2", defaultValue = "0") val motionMps2: Float = 0f,
    @ColumnInfo(name = "peak_motion_mps2", defaultValue = "0") val peakMotionMps2: Float = 0f,
    @ColumnInfo(name = "motion_peak_count", defaultValue = "0") val motionPeakCount: Int = 0,
    @ColumnInfo(name = "lateral_peak_mps2", defaultValue = "0") val lateralPeakMps2: Float = 0f,
    @ColumnInfo(name = "motion_sample_count", defaultValue = "0") val motionSampleCount: Int = 0,
)

/** One recorded GPS point of the workout route. */
@Entity(tableName = "workout_track_point", primaryKeys = ["session_id", "point_index"])
internal data class WorkoutTrackPointEntity(
    @ColumnInfo(name = "session_id") val sessionId: Long,
    @ColumnInfo(name = "point_index") val pointIndex: Int,
    val latitude: Double,
    val longitude: Double,
    @ColumnInfo(name = "elapsed_ms") val elapsedMs: Long,
    @ColumnInfo(name = "accuracy_m") val accuracyMeters: Float,
    /** Accelerometer confirmation flag; null for older recordings or unverified points. */
    @ColumnInfo(name = "motion_confirmed") val motionConfirmed: Boolean? = null,
    @ColumnInfo(name = "motion_confidence") val motionConfidence: Float? = null,
)

/** One automatic stop (dwell within a small radius) inside a workout route. */
@Entity(tableName = "workout_stop", primaryKeys = ["session_id", "stop_index"])
internal data class WorkoutStopEntity(
    @ColumnInfo(name = "session_id") val sessionId: Long,
    @ColumnInfo(name = "stop_index") val stopIndex: Int,
    @ColumnInfo(name = "start_elapsed_ms") val startElapsedMs: Long,
    @ColumnInfo(name = "end_elapsed_ms") val endElapsedMs: Long,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    val steps: Int,
    @ColumnInfo(name = "distance_m") val distanceMeters: Float,
    val latitude: Double,
    val longitude: Double,
    @ColumnInfo(name = "radius_m") val radiusMeters: Float,
)

/** Session with its laps, chart samples and route, loaded by Room in one query. */
internal data class WorkoutSessionWithDetails(
    @Embedded val session: WorkoutSessionEntity,
    @Relation(parentColumn = "id", entityColumn = "session_id") val laps: List<WorkoutLapEntity>,
    @Relation(parentColumn = "id", entityColumn = "session_id") val samples: List<WorkoutSampleEntity>,
    @Relation(parentColumn = "id", entityColumn = "session_id")
    val trackPoints: List<WorkoutTrackPointEntity>,
    @Relation(parentColumn = "id", entityColumn = "session_id") val stops: List<WorkoutStopEntity>,
)
