package com.stopokhod.app.feature.today

import androidx.compose.runtime.Immutable
import com.stopokhod.app.core.model.CalculateMetrics
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.UserSettings

/**
 * Everything the Today screen renders.
 *
 * The numbers are already computed by [CalculateMetrics]: the composable formats values but never
 * derives them (docs/AUDIT.md A4).
 */
@Immutable
data class TodayUiState(
    val steps: Int = 0,
    val goal: Goal = Goal.Default,
    val progress: Float = 0f,
    val percent: Int = 0,
    val distanceKm: Float = 0f,
    val caloriesKcal: Int = 0,
    val source: StepSourceType = StepSourceType.NONE,
    val hasAnySource: Boolean = true,
) {
    companion object {
        fun from(
            today: StepDay,
            settings: UserSettings,
            source: StepSourceType,
            hasAnySource: Boolean,
            metrics: CalculateMetrics,
        ): TodayUiState {
            val computed = metrics.of(today.steps, settings.goal, settings.weight, settings.stepLength)
            return TodayUiState(
                steps = computed.steps,
                goal = settings.goal,
                progress = computed.progress,
                percent = computed.percent,
                distanceKm = computed.distanceKm,
                caloriesKcal = computed.caloriesKcal,
                source = source,
                hasAnySource = hasAnySource,
            )
        }
    }
}
