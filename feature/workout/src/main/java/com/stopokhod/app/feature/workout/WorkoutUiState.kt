package com.stopokhod.app.feature.workout

import androidx.compose.runtime.Immutable
import com.stopokhod.app.core.model.DistanceUnit
import com.stopokhod.app.core.model.LapMeasureState
import com.stopokhod.app.core.model.MapProjection
import com.stopokhod.app.core.model.RouteCorrection
import com.stopokhod.app.core.model.RoutePoint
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
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

/** Unit used to display workout speed on the results screen. */
enum class SpeedUnit {
    KMH,
    SPM,
}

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
    val maxDistanceMeters: Float = maxDistanceKm * METERS_PER_KM,
    val maxSpeedKmh: Float = 0f,
    val maxCadenceSpm: Int = 0,
    val maxElapsedMs: Long = 0L,
    /** Positions 0..1 of lap boundaries on the time axis. */
    val lapBoundaries: ImmutableList<Float> = persistentListOf(),
)

@Immutable
data class WorkoutLapUi(
    val index: Int,
    val durationMs: Long,
    val steps: Int,
    val distanceMeters: Float,
    val averageSpeedKmh: Float,
    val averageCadenceSpm: Int = 0,
)

@Immutable
data class WorkoutSummaryUi(
    val name: String? = null,
    val startedAtEpochMs: Long,
    val durationMs: Long,
    val steps: Int,
    val distanceKm: Float,
    val distanceMeters: Float = distanceKm * METERS_PER_KM,
    val averageSpeedKmh: Float,
    val maxSpeedKmh: Float,
    val averageCadenceSpm: Int,
    val maxCadenceSpm: Int,
    val lapsCount: Int,
    val source: StepSourceType?,
    val kind: WorkoutKind,
    val lapLengthMeters: Float?,
    val goalLaps: Int?,
    val usesGpsDistance: Boolean = false,
    val hasRoute: Boolean = false,
    val routeLengthKm: Float = 0f,
    val routeLengthMeters: Float = routeLengthKm * METERS_PER_KM,
)

@Immutable
data class RoutePreviewUi(
    val points: ImmutableList<MapPointUi> = persistentListOf(),
)

@Immutable
data class HistoryWorkoutUi(
    val id: Long,
    val summary: WorkoutSummaryUi,
    val routePreview: RoutePreviewUi = RoutePreviewUi(),
)

@Immutable
data class WorkoutDetailUi(
    val id: Long,
    val summary: WorkoutSummaryUi,
    val laps: ImmutableList<WorkoutLapUi>,
    val chart: WorkoutChartUi,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
)

/** One day of the history calendar with the number of workouts on it. */
@Immutable
data class WorkoutHistoryDayUi(
    val date: LocalDate,
    val count: Int,
)

/** State of the workout history screen with the month calendar and the selected day list. */
@Immutable
data class WorkoutHistoryUi(
    val month: YearMonth,
    val days: ImmutableMap<LocalDate, Int> = persistentMapOf(),
    val selectedDate: LocalDate? = null,
    val selectedSessions: ImmutableList<HistoryWorkoutUi> = persistentListOf(),
    val canGoNextMonth: Boolean = false,
    val totalCount: Int = 0,
    val today: LocalDate = LocalDate.of(2024, 1, 1),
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

/** State of the standalone GPS lap measurement, or null when no measurement is shown. */
@Immutable
data class LapMeasureUi(
    val active: Boolean = false,
    val paused: Boolean = false,
    val elapsedMs: Long = 0L,
    val distanceMeters: Float = 0f,
    val speedKmh: Float = 0f,
    val pointCount: Int = 0,
    val resultDistanceMeters: Float? = null,
    val resultDurationMs: Long = 0L,
    val failure: TrackingFailure? = null,
    val canApply: Boolean = false,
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
    val measure: LapMeasureUi? = null,
    val lapLengthSaveFailed: Boolean = false,
    val history: ImmutableList<HistoryWorkoutUi> = persistentListOf(),
    val historyTotal: Int = 0,
    val historyScreen: WorkoutHistoryUi? = null,
    val detail: WorkoutDetailUi? = null,
    val trashFailed: Boolean = false,
    val renameFailed: Boolean = false,
    val distanceUnit: DistanceUnit = DistanceUnit.KM,
    val distanceUnitSaveFailed: Boolean = false,
    val planSaveFailed: Boolean = false,
    val savedLapLengthMeters: Float? = null,
)

internal fun LapMeasureState.toUi(): LapMeasureUi? =
    when (this) {
        LapMeasureState.Idle -> {
            null
        }

        is LapMeasureState.Active -> {
            LapMeasureUi(
                active = true,
                paused = paused,
                elapsedMs = elapsedMs,
                distanceMeters = distanceMeters,
                speedKmh = speedKmh,
                pointCount = pointCount,
            )
        }

        is LapMeasureState.Finished -> {
            LapMeasureUi(
                resultDistanceMeters = distanceMeters,
                resultDurationMs = durationMs,
                canApply = distanceMeters in WorkoutPlanSpec.LapLengthRange,
            )
        }

        is LapMeasureState.Failed -> {
            LapMeasureUi(failure = reason)
        }
    }

internal fun WorkoutState.Active.toUi(): ActiveWorkoutUi = toUi(laps.map { it.toUi() }.toImmutableList())

internal fun WorkoutState.Active.toUi(lapsUi: ImmutableList<WorkoutLapUi>): ActiveWorkoutUi =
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
        laps = lapsUi,
        chart = buildChart(samples, stepLengthCm, laps.map { it.durationMs }),
        kind = kind,
        lapLengthMeters = lapLengthMeters,
        autoLap = autoLap,
        goalLaps = goalLaps,
        goalReached = goalReached,
        stepLengthCm = stepLengthCm,
        source = source,
    )

/**
 * Caches the mapped lap rows across live sensor ticks.
 *
 * [WorkoutEngine.snapshot] returns a fresh list on every tick even when no lap was added, so
 * re-mapping every lap on each tick is O(laps) work per frame on long interval series. Laps are
 * append-only: matching the size and the last lap is enough to reuse the immutable UI list.
 */
internal class ActiveLapUiCache {
    private var cachedSize: Int = -1
    private var cachedLast: WorkoutLap? = null
    private var cached: ImmutableList<WorkoutLapUi> = persistentListOf()

    fun map(laps: List<WorkoutLap>): ImmutableList<WorkoutLapUi> {
        val last = laps.lastOrNull()
        if (laps.size == cachedSize && last == cachedLast) return cached
        cached = laps.map { it.toUi() }.toImmutableList()
        cachedSize = laps.size
        cachedLast = last
        return cached
    }
}

internal fun WorkoutSession.toSummaryUi(routeCorrectionEnabled: Boolean = true): WorkoutSummaryUi =
    toSummaryUi(cleanedRoute(routeCorrectionEnabled), routeCorrectionEnabled)

private fun WorkoutSession.toSummaryUi(
    cleanedRoute: List<RoutePoint>,
    routeCorrectionEnabled: Boolean,
): WorkoutSummaryUi {
    val usesCleanedGps = routeCorrectionEnabled && usesGpsDistance && cleanedRoute.size > 1
    val cleanedDistanceMeters =
        if (usesCleanedGps) MapProjection.routeLengthMeters(cleanedRoute) else distanceMeters
    val cleanedAverageSpeed =
        if (usesCleanedGps && activeDurationMs > 0L) {
            cleanedDistanceMeters / (activeDurationMs / 1000f) * 3.6f
        } else {
            averageSpeedKmh
        }
    val cleanedMaxSpeed =
        if (usesCleanedGps) {
            RouteCorrection.maxSpeedKmh(cleanedRoute).toFloat()
        } else {
            maxSpeedKmh
        }
    return WorkoutSummaryUi(
        name = name,
        startedAtEpochMs = startedAtEpochMs,
        durationMs = activeDurationMs,
        steps = steps,
        distanceKm = cleanedDistanceMeters / METERS_PER_KM,
        distanceMeters = cleanedDistanceMeters,
        averageSpeedKmh = cleanedAverageSpeed,
        maxSpeedKmh = cleanedMaxSpeed,
        averageCadenceSpm = cadenceSpm(steps, activeDurationMs),
        maxCadenceSpm = speedKmhToSpm(cleanedMaxSpeed, stepLengthCm),
        lapsCount = lapsCount,
        source = source,
        kind = kind,
        lapLengthMeters = lapLengthMeters,
        goalLaps = goalLaps,
        usesGpsDistance = usesGpsDistance,
        hasRoute = cleanedRoute.size > 1,
        routeLengthKm = MapProjection.routeLengthMeters(cleanedRoute) / METERS_PER_KM,
        routeLengthMeters = MapProjection.routeLengthMeters(cleanedRoute),
    )
}

internal fun WorkoutSession.toHistoryUi(routeCorrectionEnabled: Boolean = true): HistoryWorkoutUi {
    val cleanedRoute = cleanedRoute(routeCorrectionEnabled)
    val previewPoints = MapProjection.routeThumbnail(cleanedRoute).map { MapPointUi(it.x, it.y) }
    return HistoryWorkoutUi(
        id = id,
        summary = toSummaryUi(cleanedRoute, routeCorrectionEnabled),
        routePreview = RoutePreviewUi(points = previewPoints.toImmutableList()),
    )
}

internal fun WorkoutSession.toDetailUi(routeCorrectionEnabled: Boolean = true): WorkoutDetailUi {
    val cleanedRoute = cleanedRoute(routeCorrectionEnabled)
    val cleanedSamples =
        if (routeCorrectionEnabled && usesGpsDistance && cleanedRoute.size > 1) {
            resampleGpsSamples(samples, cleanedRoute)
        } else {
            samples
        }
    return WorkoutDetailUi(
        id = id,
        summary = toSummaryUi(cleanedRoute, routeCorrectionEnabled),
        laps = laps.map { it.toUi() }.toImmutableList(),
        chart = buildChart(cleanedSamples, stepLengthCm, laps.map { it.durationMs }),
    )
}

private fun WorkoutSession.cleanedRoute(routeCorrectionEnabled: Boolean): List<RoutePoint> =
    if (routeCorrectionEnabled && route.size > 1) RouteCorrection.correctRoute(route) else route

/** Rebuilds GPS distance/speed chart samples from the cleaned route so old spikes disappear. */
private fun resampleGpsSamples(
    samples: List<WorkoutSample>,
    route: List<RoutePoint>,
): List<WorkoutSample> {
    if (samples.isEmpty() || route.size < 2) return samples
    val cumulative = DoubleArray(route.size)
    for (index in 1 until route.size) {
        cumulative[index] =
            cumulative[index - 1] +
            MapProjection.distanceMeters(
                route[index - 1].latitude,
                route[index - 1].longitude,
                route[index].latitude,
                route[index].longitude,
            )
    }
    return samples.map { sample ->
        sample.copy(
            distanceMeters = routeDistanceAt(sample.elapsedMs, route, cumulative).toFloat(),
            speedKmh = routeSpeedAt(sample.elapsedMs, route, cumulative),
        )
    }
}

private fun routeDistanceAt(
    elapsedMs: Long,
    route: List<RoutePoint>,
    cumulative: DoubleArray,
): Double {
    if (elapsedMs <= route.first().elapsedMs) return 0.0
    if (elapsedMs >= route.last().elapsedMs) return cumulative.last()
    for (index in 1 until route.size) {
        if (elapsedMs <= route[index].elapsedMs) {
            val span = (route[index].elapsedMs - route[index - 1].elapsedMs).coerceAtLeast(1L)
            val fraction = (elapsedMs - route[index - 1].elapsedMs).toDouble() / span
            return cumulative[index - 1] + (cumulative[index] - cumulative[index - 1]) * fraction
        }
    }
    return cumulative.last()
}

private fun routeSpeedAt(
    elapsedMs: Long,
    route: List<RoutePoint>,
    cumulative: DoubleArray,
): Float {
    if (route.size < 2) return 0f
    for (index in 1 until route.size) {
        if (elapsedMs <= route[index].elapsedMs) {
            val dtSeconds = (route[index].elapsedMs - route[index - 1].elapsedMs) / 1000f
            if (dtSeconds <= 0f) return 0f
            return ((cumulative[index] - cumulative[index - 1]) / dtSeconds * 3.6).toFloat()
        }
    }
    return 0f
}

private fun WorkoutLap.toUi(): WorkoutLapUi =
    WorkoutLapUi(
        index = index,
        durationMs = durationMs,
        steps = steps,
        distanceMeters = distanceMeters,
        averageSpeedKmh = averageSpeedKmh,
        averageCadenceSpm = cadenceSpm(steps, durationMs),
    )

internal fun buildChart(
    samples: List<WorkoutSample>,
    stepLengthCm: Float = StepLength.Default.centimeters,
    lapDurationsMs: List<Long> = emptyList(),
): WorkoutChartUi {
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
    val boundaries =
        if (maxElapsed > 0L && lapDurationsMs.size > 1) {
            var cumulative = 0L
            lapDurationsMs
                .dropLast(1)
                .map { duration ->
                    cumulative += duration
                    (cumulative.toFloat() / maxElapsed).coerceIn(0f, 1f)
                }.toImmutableList()
        } else {
            persistentListOf()
        }
    return WorkoutChartUi(
        points = points,
        maxDistanceKm = maxDistance / METERS_PER_KM,
        maxDistanceMeters = maxDistance,
        maxSpeedKmh = maxSpeed,
        maxCadenceSpm = speedKmhToSpm(maxSpeed, stepLengthCm),
        maxElapsedMs = maxElapsed,
        lapBoundaries = boundaries,
    )
}

/** Average cadence of a session or lap: steps over active time in minutes. */
internal fun cadenceSpm(
    steps: Int,
    durationMs: Long,
): Int = if (durationMs <= 0L) 0 else (steps * MILLIS_PER_MINUTE / durationMs).toInt()

/** Converts a speed to the equivalent cadence using the session step length. */
internal fun speedKmhToSpm(
    speedKmh: Float,
    stepLengthCm: Float,
): Int =
    if (stepLengthCm <= 0f) {
        0
    } else {
        (speedKmh * METERS_PER_KM / MINUTES_PER_HOUR / (stepLengthCm / CENTIMETERS_PER_METER)).roundToInt()
    }

private const val METERS_PER_KM = 1000f
private const val MINUTES_PER_HOUR = 60f
private const val CENTIMETERS_PER_METER = 100f
private const val MILLIS_PER_MINUTE = 60_000L
private const val MIN_CHART_POINTS = 2
