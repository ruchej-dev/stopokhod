package com.stopokhod.app.feature.workout

import com.stopokhod.app.core.model.MapProjection
import com.stopokhod.app.core.model.RouteCorrection
import com.stopokhod.app.core.model.RoutePoint
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutLap
import com.stopokhod.app.core.model.WorkoutSample
import com.stopokhod.app.core.model.WorkoutSession
import kotlinx.collections.immutable.toImmutableList
import java.time.Instant
import kotlin.math.roundToInt

/**
 * Fixtures for RuStore screenshots derived from the user's real recorded tracks.
 *
 * Coordinates come from the anonymised test resources under `src/test/resources/store`; the dates
 * and session names are synthetic so the store listing does not expose when the walks happened.
 */
internal object StoreWorkoutFixtures {
    private const val POINT_INTERVAL_MS = 5_000L

    fun route(file: String): List<RoutePoint> {
        val text =
            checkNotNull(javaClass.classLoader?.getResourceAsStream("store/$file")) {
                "Missing store route fixture $file"
            }.bufferedReader().use { it.readText() }
        val points =
            Regex("""<trkpt lat="([^"]+)" lon="([^"]+)"/>""")
                .findAll(text)
                .map { match ->
                    RoutePoint(
                        latitude = match.groupValues[1].toDouble(),
                        longitude = match.groupValues[2].toDouble(),
                        elapsedMs = 0L,
                        accuracyMeters = 4f,
                    )
                }.toList()
        check(points.size > 2) { "Route fixture $file is empty" }
        return points.mapIndexed { index, point ->
            point.copy(elapsedMs = index * POINT_INTERVAL_MS)
        }
    }

    fun correctedRoute(file: String): List<RoutePoint> = RouteCorrection.correctRoute(route(file))

    fun freeGpsSession(
        id: Long,
        name: String,
        routeFile: String,
        startedAt: String,
        durationMs: Long,
        steps: Int,
    ): WorkoutSession {
        val route = RouteCorrection.correctRoute(route(routeFile))
        val distance = MapProjection.routeLengthMeters(route)
        val startedAtMs = Instant.parse(startedAt).toEpochMilli()
        return WorkoutSession(
            id = id,
            name = name,
            startedAtEpochMs = startedAtMs,
            endedAtEpochMs = startedAtMs + durationMs,
            activeDurationMs = durationMs,
            steps = steps,
            distanceMeters = distance,
            averageSpeedKmh = distance / 1000f / (durationMs / 3_600_000f),
            maxSpeedKmh = distance / 1000f / (durationMs / 3_600_000f) * 1.25f,
            stepLengthCm = 75f,
            source = StepSourceType.STEP_COUNTER,
            kind = WorkoutKind.FREE,
            usesGpsDistance = true,
            route = route,
            samples = samples(durationMs, distance, steps),
        )
    }

    fun lapsSession(
        id: Long,
        name: String,
        routeFile: String,
        startedAt: String,
        lapLengthMeters: Float,
        lapCount: Int,
        goalLaps: Int,
    ): WorkoutSession {
        val startedAtMs = Instant.parse(startedAt).toEpochMilli()
        val lapDurationMs = 204_000L
        val durationMs = lapDurationMs * lapCount
        val stepsPerLap = 530
        val speed = lapLengthMeters / (lapDurationMs / 1000f) * 3.6f
        val laps =
            (1..lapCount).map { index ->
                WorkoutLap(
                    index = index,
                    durationMs = lapDurationMs,
                    steps = stepsPerLap,
                    distanceMeters = lapLengthMeters,
                    averageSpeedKmh = speed,
                )
            }
        val distance = lapLengthMeters * lapCount
        return WorkoutSession(
            id = id,
            name = name,
            startedAtEpochMs = startedAtMs,
            endedAtEpochMs = startedAtMs + durationMs,
            activeDurationMs = durationMs,
            steps = stepsPerLap * lapCount,
            distanceMeters = distance,
            averageSpeedKmh = speed,
            maxSpeedKmh = speed * 1.12f,
            stepLengthCm = 75f,
            source = StepSourceType.STEP_COUNTER,
            kind = WorkoutKind.LAPS,
            lapLengthMeters = lapLengthMeters,
            goalLaps = goalLaps,
            route = RouteCorrection.correctRoute(route(routeFile)),
            laps = laps,
            samples = samples(durationMs, distance, stepsPerLap * lapCount),
        )
    }

    fun walkSession(): WorkoutSession =
        freeGpsSession(
            id = 1L,
            name = "Утренняя прогулка",
            routeFile = "store_route_walk.gpx",
            startedAt = "2026-12-14T09:15:00Z",
            durationMs = 1_421_000L,
            steps = 2_740,
        )

    fun loopSession(): WorkoutSession =
        lapsSession(
            id = 2L,
            name = "Круги в парке",
            routeFile = "store_route_loop.gpx",
            startedAt = "2026-12-14T18:40:00Z",
            lapLengthMeters = 400f,
            lapCount = 2,
            goalLaps = 5,
        )

    fun eveningSession(): WorkoutSession =
        freeGpsSession(
            id = 3L,
            name = "Вечерняя прогулка",
            routeFile = "store_route_evening.gpx",
            startedAt = "2026-12-12T17:30:00Z",
            durationMs = 1_260_000L,
            steps = 2_320,
        )

    fun squareSession(): WorkoutSession =
        freeGpsSession(
            id = 4L,
            name = "Дневная прогулка",
            routeFile = "store_route_square.gpx",
            startedAt = "2026-12-10T12:05:00Z",
            durationMs = 1_050_000L,
            steps = 1_760,
        )

    fun allSessions(): List<WorkoutSession> = listOf(walkSession(), loopSession(), eveningSession(), squareSession())

    fun activeFreeState(): ActiveWorkoutUi {
        val totalDurationMs = 2_052_000L
        val totalDistance = 4_120f
        val totalSteps = 3_860
        val lapDurationMs = 204_000L
        val lapSpeed = 400f / (lapDurationMs / 1000f) * 3.6f
        val laps =
            (1..10)
                .map { index ->
                    WorkoutLapUi(
                        index = index,
                        durationMs = lapDurationMs,
                        steps = 386,
                        distanceMeters = 400f,
                        averageSpeedKmh = lapSpeed,
                        averageCadenceSpm = 114,
                    )
                }.toImmutableList()
        return ActiveWorkoutUi(
            elapsedMs = totalDurationMs,
            steps = totalSteps,
            distanceMeters = totalDistance,
            distanceKm = totalDistance / 1000f,
            speedKmh = 7.1f,
            cadenceSpm = 118,
            metersPerMinute = 88f,
            maxSpeedKmh = 7.6f,
            paused = false,
            currentLapIndex = 11,
            currentLapDistanceMeters = 120f,
            currentLapDurationMs = 70_000L,
            laps = laps,
            chart = buildChart(samples(totalDurationMs, totalDistance, totalSteps)),
            kind = WorkoutKind.FREE,
            lapLengthMeters = null,
            autoLap = false,
            goalLaps = null,
            goalReached = false,
            stepLengthCm = 75f,
            source = StepSourceType.STEP_COUNTER,
        )
    }

    private fun samples(
        durationMs: Long,
        distanceMeters: Float,
        steps: Int,
    ): List<WorkoutSample> {
        val count = 48
        val baseSpeed = distanceMeters / 1000f / (durationMs / 3_600_000f)
        return (1..count).map { index ->
            val fraction = index.toFloat() / count
            WorkoutSample(
                elapsedMs = (durationMs * fraction).roundToInt().toLong(),
                distanceMeters = distanceMeters * fraction,
                speedKmh = (baseSpeed + (index % 5 - 2) * 0.18f).coerceAtLeast(0.1f),
                steps = (steps * fraction).roundToInt(),
            )
        }
    }
}
