package com.stopokhod.app.feature.workout

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.RoutePoint
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.TrackingFailure
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutLap
import com.stopokhod.app.core.model.WorkoutSample
import com.stopokhod.app.core.model.WorkoutSession
import kotlinx.collections.immutable.persistentListOf

/** Edge states of the Workout tab for previews and design review (docs/AGENTS.md §4 rule 20). */
class WorkoutStateProvider : PreviewParameterProvider<WorkoutUiState> {
    override val values =
        sequenceOf(
            WorkoutUiState(
                history = persistentListOf(sampleSession(1).toHistoryUi(), sampleSession(2).toHistoryUi()),
                historyTotal = 12,
            ),
            WorkoutUiState(
                historyTotal = 12,
                historyScreen =
                    WorkoutHistoryUi(
                        month = java.time.YearMonth.of(2025, 5),
                        days =
                            kotlinx.collections.immutable.persistentMapOf(
                                java.time.LocalDate.of(2025, 5, 3) to 1,
                                java.time.LocalDate.of(2025, 5, 12) to 2,
                                java.time.LocalDate.of(2025, 5, 19) to 1,
                            ),
                        selectedDate = java.time.LocalDate.of(2025, 5, 12),
                        selectedSessions = persistentListOf(sampleSession(1).toHistoryUi()),
                        totalCount = 12,
                        today = java.time.LocalDate.of(2025, 5, 15),
                    ),
            ),
            WorkoutUiState(active = sampleActive(paused = false)),
            WorkoutUiState(active = sampleActive(paused = true)),
            WorkoutUiState(kind = WorkoutKind.LAPS, goalLapsInput = "10", lapLengthInput = "384"),
            WorkoutUiState(
                kind = WorkoutKind.LAPS,
                measure =
                    LapMeasureUi(
                        active = true,
                        elapsedMs = 185_000L,
                        distanceMeters = 384.6f,
                        speedKmh = 5.4f,
                        pointCount = 42,
                    ),
            ),
            WorkoutUiState(
                kind = WorkoutKind.LAPS,
                measure =
                    LapMeasureUi(
                        resultDistanceMeters = 384.6f,
                        resultDurationMs = 185_000L,
                        canApply = true,
                    ),
            ),
            WorkoutUiState(failure = TrackingFailure.MISSING_PERMISSION),
        )
}

internal fun sampleSession(id: Long): WorkoutSession {
    val steps = 6_400
    val durationMs = 52 * 60_000L
    val lapLength = 400f
    val lapCount = 10
    val distance = lapCount * lapLength
    val lapDuration = durationMs / lapCount
    val lapSteps = steps / lapCount
    val lapSpeed = lapLength / (lapDuration / 1000f) * 3.6f
    val laps =
        (1..lapCount).map { index ->
            WorkoutLap(
                index = index,
                durationMs = lapDuration,
                steps = lapSteps,
                distanceMeters = lapLength,
                averageSpeedKmh = lapSpeed,
            )
        }
    val samples =
        (0..10).map { index ->
            WorkoutSample(
                elapsedMs = durationMs * index / 10,
                distanceMeters = distance * index / 10,
                speedKmh = if (index == 0 || index == 10) 0f else lapSpeed + (index % 3) * 0.4f,
                steps = steps * index / 10,
            )
        }
    return WorkoutSession(
        id = id,
        startedAtEpochMs = 1_714_000_000_000L + id * 86_400_000L,
        endedAtEpochMs = 1_714_000_000_000L + id * 86_400_000L + durationMs,
        activeDurationMs = durationMs,
        steps = steps,
        distanceMeters = distance,
        averageSpeedKmh = lapSpeed,
        maxSpeedKmh = 6.1f,
        stepLengthCm = 75f,
        source = StepSourceType.STEP_COUNTER,
        kind = WorkoutKind.LAPS,
        lapLengthMeters = lapLength,
        goalLaps = lapCount,
        route =
            (0..10).map { index ->
                RoutePoint(
                    latitude = 55.7500 + index * 0.0005,
                    longitude = 37.6000 + index * 0.0007,
                    elapsedMs = durationMs * index / 10,
                    accuracyMeters = 5f,
                )
            },
        laps = laps,
        samples = samples,
    )
}

private fun sampleActive(paused: Boolean): ActiveWorkoutUi =
    ActiveWorkoutUi(
        elapsedMs = 1_245_000L,
        steps = 2_180,
        distanceMeters = 635f,
        distanceKm = 0.635f,
        speedKmh = 5.2f,
        cadenceSpm = 116,
        metersPerMinute = 87f,
        maxSpeedKmh = 6.4f,
        paused = paused,
        currentLapIndex = 2,
        currentLapDistanceMeters = 235f,
        currentLapDurationMs = 180_000L,
        laps = persistentListOf(WorkoutLap(1, 240_000L, 534, 400f, 6.0f).toPreviewLap()),
        chart = buildChart(sampleSession(1).samples),
        kind = WorkoutKind.LAPS,
        lapLengthMeters = 400f,
        autoLap = true,
        goalLaps = 10,
        goalReached = false,
        stepLengthCm = 75f,
        source = StepSourceType.STEP_COUNTER,
    )

private fun WorkoutLap.toPreviewLap(): WorkoutLapUi =
    WorkoutLapUi(
        index = index,
        durationMs = durationMs,
        steps = steps,
        distanceMeters = distanceMeters,
        averageSpeedKmh = averageSpeedKmh,
    )

@Preview(name = "Workout · light", showBackground = true, widthDp = 360, heightDp = 900)
@Preview(
    name = "Workout · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Preview(name = "Workout · ru", showBackground = true, widthDp = 360, heightDp = 900, locale = "ru")
@Preview(name = "Workout · font 200%", showBackground = true, widthDp = 360, heightDp = 900, fontScale = 2f)
@Composable
private fun WorkoutScreenPreview(
    @PreviewParameter(WorkoutStateProvider::class) state: WorkoutUiState,
) {
    StopokhodTheme {
        WorkoutScreen(state = state, actions = WorkoutActions())
    }
}

@Preview(name = "Workout history · light", showBackground = true, widthDp = 360, heightDp = 900)
@Preview(name = "Workout history · ru", showBackground = true, widthDp = 360, heightDp = 900, locale = "ru")
@Composable
private fun WorkoutHistoryPreview() {
    StopokhodTheme {
        WorkoutHistoryScreen(
            state =
                WorkoutHistoryUi(
                    month = java.time.YearMonth.of(2025, 5),
                    days =
                        kotlinx.collections.immutable.persistentMapOf(
                            java.time.LocalDate.of(2025, 5, 3) to 1,
                            java.time.LocalDate.of(2025, 5, 12) to 2,
                            java.time.LocalDate.of(2025, 5, 19) to 1,
                        ),
                    selectedDate = java.time.LocalDate.of(2025, 5, 12),
                    selectedSessions = persistentListOf(sampleSession(1).toHistoryUi()),
                    totalCount = 12,
                    today = java.time.LocalDate.of(2025, 5, 15),
                ),
            distanceUnit = com.stopokhod.app.core.model.DistanceUnit.KM,
            onBack = {},
        )
    }
}

@Preview(name = "Workout detail · light", showBackground = true, widthDp = 360, heightDp = 900)
@Preview(
    name = "Workout detail · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Preview(name = "Workout detail · ru", showBackground = true, widthDp = 360, heightDp = 900, locale = "ru")
@Preview(name = "Workout detail · font 200%", showBackground = true, widthDp = 360, heightDp = 900, fontScale = 2f)
@Composable
private fun WorkoutDetailPreview() {
    StopokhodTheme {
        WorkoutDetailScreen(detail = sampleSession(1).toDetailUi(), onBack = {})
    }
}
