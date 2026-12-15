package com.stopokhod.app.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Versioned JSON data exchange protocol between Stopokhod and external tools (PC sync, debug
 * utilities, other apps). See `docs/PROTOCOL.md`; bump [VERSION] on any breaking change.
 */
object DataProtocol {
    const val NAME = "stopokhod.data"
    const val VERSION = 1
}

@Serializable
data class DataBundle(
    val protocol: String = DataProtocol.NAME,
    val protocolVersion: Int = DataProtocol.VERSION,
    val exportedAtEpochMs: Long,
    val appVersion: String? = null,
    val settings: SettingsPayload? = null,
    val steps: List<StepDayPayload>? = null,
    val workouts: List<WorkoutPayload>? = null,
)

@Serializable
data class SettingsPayload(
    val goal: Int,
    val weightKg: Float,
    val stepLengthCm: Float,
    val sensitivity: Int,
    val appIcon: String,
    val trackingPaused: Boolean,
    val crashReportsOptOut: Boolean,
    val analyticsOptIn: Boolean,
    val appLanguage: String,
    val mapProvider: String,
    val routeDetail: String,
    val routeCorrectionEnabled: Boolean,
    val onboardingCompleted: Boolean,
    val showEmptyDays: Boolean,
    val healthConnectEnabled: Boolean,
    val lapLengthMeters: Float = WorkoutPlanSpec.DEFAULT_LAP_LENGTH_METERS,
    val distanceUnit: String = DistanceUnit.KM.name,
    val workoutKind: String = WorkoutKind.FREE.name,
    val workoutAutoLap: Boolean = true,
    val workoutGoalLaps: Int? = WorkoutPlanSpec.DEFAULT_GOAL_LAPS,
    val workoutRecordRoute: Boolean = false,
    val workoutUseGpsDistance: Boolean = false,
)

@Serializable
data class StepDayPayload(
    val date: String,
    val steps: Int,
)

@Serializable
data class RoutePointPayload(
    val latitude: Double,
    val longitude: Double,
    val elapsedMs: Long,
    val accuracyMeters: Float,
)

@Serializable
data class WorkoutLapPayload(
    val index: Int,
    val durationMs: Long,
    val steps: Int,
    val distanceMeters: Float,
    val averageSpeedKmh: Float,
)

@Serializable
data class WorkoutSamplePayload(
    val elapsedMs: Long,
    val distanceMeters: Float,
    val speedKmh: Float,
    val steps: Int,
)

@Serializable
data class RouteCorrectionPayload(
    val inputPoints: Int,
    val acceptedPoints: Int,
    val rejectedAccuracy: Int,
    val rejectedSpeed: Int,
    val rejectedInnovation: Int,
)

@Serializable
data class WorkoutPayload(
    val id: Long,
    val name: String? = null,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long,
    val activeDurationMs: Long,
    val steps: Int,
    val distanceMeters: Float,
    val averageSpeedKmh: Float,
    val maxSpeedKmh: Float,
    val stepLengthCm: Float,
    val source: String? = null,
    val kind: String,
    val lapLengthMeters: Float? = null,
    val goalLaps: Int? = null,
    val usesGpsDistance: Boolean,
    val laps: List<WorkoutLapPayload>,
    val samples: List<WorkoutSamplePayload>,
    val route: List<RoutePointPayload>,
    val correctedRoute: List<RoutePointPayload>? = null,
    val routeCorrection: RouteCorrectionPayload? = null,
)

/** Encodes and decodes the protocol envelope; unknown future fields are ignored on read. */
object DataProtocolCodec {
    private val json =
        Json {
            prettyPrint = true
            encodeDefaults = true
            explicitNulls = false
            ignoreUnknownKeys = true
        }

    fun encode(bundle: DataBundle): String = json.encodeToString(bundle)

    fun decode(text: String): Result<DataBundle> =
        try {
            Result.success(json.decodeFromString<DataBundle>(text))
        } catch (e: SerializationException) {
            Result.failure(e)
        } catch (e: IllegalArgumentException) {
            Result.failure(e)
        }
}
