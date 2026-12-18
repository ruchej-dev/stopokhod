package com.stopokhod.app.feature.today

import androidx.compose.runtime.Immutable
import com.stopokhod.app.core.model.CalculateMetrics
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.TrackingState
import com.stopokhod.app.core.model.UserSettings

/**
 * Everything the Today screen renders.
 *
 * The numbers are already computed by [CalculateMetrics]: the composable formats values but never
 * derives them (docs/AUDIT.md A4). [tracking] carries the real state of step counting instead of
 * overloading a source enum (docs/AUDIT.md A8).
 */
@Immutable
data class TodayUiState(
    val steps: Int = 0,
    val goal: Goal = Goal.Default,
    val progress: Float = 0f,
    val percent: Int = 0,
    val distanceKm: Float = 0f,
    val caloriesKcal: Int = 0,
    val tracking: TrackingState = TrackingState.Idle,
    /** Consecutive days the daily goal was reached, including today once reached (R6.3). */
    val streakDays: Int = 0,
    /** True once today's steps reach the daily goal. */
    val goalReached: Boolean = false,
    /** True when the last manual correction of today's steps could not be saved. */
    val saveFailed: Boolean = false,
    /** True while step debug recording is on; on some devices that blocks the hardware counter. */
    val debugRecording: Boolean = false,
) {
    companion object {
        fun from(
            today: StepDay,
            settings: UserSettings,
            tracking: TrackingState,
            metrics: CalculateMetrics,
            streakDays: Int = 0,
            saveFailed: Boolean = false,
            debugRecording: Boolean = false,
        ): TodayUiState {
            val computed = metrics.of(today.steps, settings.goal, settings.weight, settings.stepLength)
            return TodayUiState(
                steps = computed.steps,
                goal = settings.goal,
                progress = computed.progress,
                percent = computed.percent,
                distanceKm = computed.distanceKm,
                caloriesKcal = computed.caloriesKcal,
                tracking = tracking,
                streakDays = streakDays,
                goalReached = computed.steps >= settings.goal.steps,
                saveFailed = saveFailed,
                debugRecording = debugRecording,
            )
        }
    }
}
