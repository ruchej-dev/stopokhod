package com.stopokhod.app.feature.workout

import androidx.compose.runtime.Immutable
import com.stopokhod.app.core.model.MapProjection
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.TrackingFailure
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutLap
import com.stopokhod.app.core.model.WorkoutPlanSpec
import com.stopokhod.app.core.model.WorkoutSample
import com.stopokhod.app.core.model.WorkoutSession
import com.stopokhod.app.core.model.WorkoutState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

/** One normalized chart point: `x` over time, both series scaled to 0..1 by their maxima. */
@Immutable
data class ChartPointUi(
    val x: Float,
    val distanceFraction: Float,
    val speedFraction: Float,
)

/** Chart data prepared in the UI model so the composable only draws it (docs/AGENTS.md §4 rule 3). */
@Immutable
data class WorkoutChartUi(
    val points: ImmutableList<ChartPointUi> = persistentListOf(),
    val maxDistanceKm: Float = 0f,
    val maxSpeedKmh: Float = 0f,
)

@Immutable
data class WorkoutLapUi(
    val index: Int,
    val durationMs: Long,
    val steps: Int,
    val distanceMeters: Float,
    val averageSpeedKmh: Float,
)

@Immutable
data class WorkoutSummaryUi(
    val startedAtEpochMs: Long,
    val durationMs: Long,
    val steps: Int,
    val distanceKm: Float,
    val averageSpeedKmh: Float,
    val maxSpeedKmh: Float,
    val lapsCount: Int,
    val source: StepSourceType?,
    val kind: WorkoutKind,
    val lapLengthMeters: Float?,
    val goalLaps: Int?,
    val usesGpsDistance: Boolean = false,
    val hasRoute: Boolean = false,
    val routeLengthKm: Float = 0f,
)

@Immutable
data class HistoryWorkoutUi(
    val id: Long,
    val summary: WorkoutSummaryUi,
)

@Immutable
data class WorkoutDetailUi(
    val id: Long,
    val summary: WorkoutSummaryUi,
    val laps: ImmutableList<WorkoutLapUi>,
    val chart: WorkoutChartUi,
)

@Immutable
data class ActiveWorkoutUi(
    val elapsedMs: Long,
    val steps: Int,
    val distanceMeters: Float,
    val distanceKm: Float,
    val speedKmh: Float,
    val cadenceSpm: Int,
    val metersPerMinute: Float,
    val maxSpeedKmh: Float,
    val paused: Boolean,
    val currentLapIndex: Int,
    val currentLapDistanceMeters: Float,
    val currentLapDurationMs: Long,
    val laps: ImmutableList<WorkoutLapUi>,
    val chart: WorkoutChartUi,
    val kind: WorkoutKind,
    val lapLengthMeters: Float?,
    val autoLap: Boolean,
    val goalLaps: Int?,
    val goalReached: Boolean,
    val stepLengthCm: Float,
    val source: StepSourceType,
)

/** Everything the Workout tab renders: live session, failure, start options and history. */
@Immutable
data class WorkoutUiState(
    val active: ActiveWorkoutUi? = null,
    val failure: TrackingFailure? = null,
    val stepLengthCm: Float = StepLength.Default.centimeters,
    val kind: WorkoutKind = WorkoutKind.FREE,
    val lapLengthInput: String = WorkoutPlanSpec.DEFAULT_LAP_LENGTH_METERS.toInt().toString(),
    val lapLengthInvalid: Boolean = false,
    val autoLap: Boolean = true,
    val goalLapsInput: String = WorkoutPlanSpec.DEFAULT_GOAL_LAPS.toString(),
    val goalLapsInvalid: Boolean = false,
    val canStart: Boolean = true,
    val recordRoute: Boolean = false,
    val useGpsDistance: Boolean = false,
    val history: ImmutableList<HistoryWorkoutUi> = persistentListOf(),
    val detail: WorkoutDetailUi? = null,
)

internal fun WorkoutState.Active.toUi(): ActiveWorkoutUi =
    ActiveWorkoutUi(
        elapsedMs = elapsedMs,
        steps = steps,
        distanceMeters = distanceMeters,
        distanceKm = distanceMeters / METERS_PER_KM,
        speedKmh = speedKmh,
        cadenceSpm = cadenceSpm,
        metersPerMinute = metersPerMinute,
        maxSpeedKmh = maxSpeedKmh,
        paused = paused,
        currentLapIndex = currentLapIndex,
        currentLapDistanceMeters = currentLapDistanceMeters,
        currentLapDurationMs = currentLapDurationMs,
        laps = laps.map { it.toUi() }.toImmutableList(),
        chart = buildChart(samples),
        kind = kind,
        lapLengthMeters = lapLengthMeters,
        autoLap = autoLap,
        goalLaps = goalLaps,
        goalReached = goalReached,
        stepLengthCm = stepLengthCm,
        source = source,
    )

internal fun WorkoutSession.toSummaryUi(): WorkoutSummaryUi =
    WorkoutSummaryUi(
        startedAtEpochMs = startedAtEpochMs,
        durationMs = activeDurationMs,
        steps = steps,
        distanceKm = distanceMeters / METERS_PER_KM,
        averageSpeedKmh = averageSpeedKmh,
        maxSpeedKmh = maxSpeedKmh,
        lapsCount = lapsCount,
        source = source,
        kind = kind,
        lapLengthMeters = lapLengthMeters,
        goalLaps = goalLaps,
        usesGpsDistance = usesGpsDistance,
        hasRoute = route.size > 1,
        routeLengthKm = MapProjection.routeLengthMeters(route) / METERS_PER_KM,
    )

internal fun WorkoutSession.toHistoryUi(): HistoryWorkoutUi = HistoryWorkoutUi(id = id, summary = toSummaryUi())

internal fun WorkoutSession.toDetailUi(): WorkoutDetailUi =
    WorkoutDetailUi(
        id = id,
        summary = toSummaryUi(),
        laps = laps.map { it.toUi() }.toImmutableList(),
        chart = buildChart(samples),
    )

private fun WorkoutLap.toUi(): WorkoutLapUi =
    WorkoutLapUi(
        index = index,
        durationMs = durationMs,
        steps = steps,
        distanceMeters = distanceMeters,
        averageSpeedKmh = averageSpeedKmh,
    )

internal fun buildChart(samples: List<WorkoutSample>): WorkoutChartUi {
    val maxElapsed = samples.maxOfOrNull { it.elapsedMs } ?: 0L
    val maxDistance = samples.maxOfOrNull { it.distanceMeters } ?: 0f
    val maxSpeed = samples.maxOfOrNull { it.speedKmh } ?: 0f
    val points =
        if (maxElapsed <= 0L || samples.size < MIN_CHART_POINTS) {
            persistentListOf()
        } else {
            samples
                .map { sample ->
                    ChartPointUi(
                        x = (sample.elapsedMs.toFloat() / maxElapsed).coerceIn(0f, 1f),
                        distanceFraction =
                            if (maxDistance > 0f) {
                                (sample.distanceMeters / maxDistance).coerceIn(0f, 1f)
                            } else {
                                0f
                            },
                        speedFraction =
                            if (maxSpeed > 0f) {
                                (sample.speedKmh / maxSpeed).coerceIn(0f, 1f)
                            } else {
                                0f
                            },
                    )
                }.toImmutableList()
        }
    return WorkoutChartUi(
        points = points,
        maxDistanceKm = maxDistance / METERS_PER_KM,
        maxSpeedKmh = maxSpeed,
    )
}

private const val METERS_PER_KM = 1000f
private const val MIN_CHART_POINTS = 2
