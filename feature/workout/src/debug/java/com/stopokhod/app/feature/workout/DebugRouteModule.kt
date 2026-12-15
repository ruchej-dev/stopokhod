package com.stopokhod.app.feature.workout

import com.stopokhod.app.core.data.WorkoutRepository
import com.stopokhod.app.core.data.di.ApplicationScope
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.RoutePoint
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutSession
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin

/** Debug binding: adds two sample GPS routes around Moscow to workout history. */
@Module
@InstallIn(SingletonComponent::class)
internal object DebugRouteModule {
    @Provides
    internal fun debugRouteControls(
        workouts: WorkoutRepository,
        clock: Clock,
        @ApplicationScope scope: CoroutineScope,
    ): DebugRouteControls =
        DebugRouteControls {
            scope.launch {
                val baseMs =
                    clock
                        .today()
                        .atStartOfDay(ZoneId.systemDefault())
                        .toInstant()
                        .toEpochMilli()
                workouts.save(
                    sampleSession(
                        startedAtMs = baseMs - 86_400_000L,
                        route = loopRoute(55.7558, 37.6173, radiusDegrees = 0.006, points = 180),
                        distanceMeters = 2_500f,
                        steps = 3_300,
                    ),
                )
                workouts.save(
                    sampleSession(
                        startedAtMs = baseMs - 172_800_000L,
                        route = loopRoute(55.7510, 37.6180, radiusDegrees = 0.014, points = 250),
                        distanceMeters = 6_200f,
                        steps = 8_200,
                    ),
                )
            }
        }

    private fun sampleSession(
        startedAtMs: Long,
        route: List<RoutePoint>,
        distanceMeters: Float,
        steps: Int,
    ): WorkoutSession {
        val durationMs = route.lastOrNull()?.elapsedMs ?: DEFAULT_DURATION_MS
        return WorkoutSession(
            startedAtEpochMs = startedAtMs,
            endedAtEpochMs = startedAtMs + durationMs,
            activeDurationMs = durationMs,
            steps = steps,
            distanceMeters = distanceMeters,
            averageSpeedKmh = distanceMeters / 1000f / (durationMs / 3_600_000f),
            maxSpeedKmh = 12f,
            stepLengthCm = 75f,
            source = StepSourceType.STEP_COUNTER,
            kind = WorkoutKind.FREE,
            route = route,
        )
    }

    private fun loopRoute(
        latitude: Double,
        longitude: Double,
        radiusDegrees: Double,
        points: Int,
    ): List<RoutePoint> =
        (0 until points).map { index ->
            val angle = 2.0 * Math.PI * index / points
            RoutePoint(
                latitude = latitude + radiusDegrees * sin(angle) * 0.65,
                longitude = longitude + radiusDegrees * cos(angle),
                elapsedMs = index * 5_000L,
                accuracyMeters = 4f,
            )
        }

    private const val DEFAULT_DURATION_MS = 600_000L
}
