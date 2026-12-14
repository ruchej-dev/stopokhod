package com.stopokhod.app.widget

import com.stopokhod.app.core.model.CalculateMetrics
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.Weight

/** Numbers the home-screen widget renders: today's steps and progress towards the goal. */
data class StepsWidgetData(
    val steps: Int,
    val goalSteps: Int,
    /** Share of the daily goal clamped to 0..1 for the progress ring. */
    val progress: Float,
    /** Whole percent of the goal; may exceed 100 once the goal is reached. */
    val percent: Int,
    val distanceKm: Float,
    val caloriesKcal: Int,
) {
    companion object {
        fun from(
            steps: Int,
            goal: Goal,
            weight: Weight,
            stepLength: StepLength,
        ): StepsWidgetData {
            val metrics = CalculateMetrics().of(steps = steps, goal = goal, weight = weight, stepLength = stepLength)
            return StepsWidgetData(
                steps = metrics.steps,
                goalSteps = goal.steps,
                progress = metrics.progress.coerceIn(0f, 1f),
                percent = metrics.percent,
                distanceKm = metrics.distanceKm,
                caloriesKcal = metrics.caloriesKcal,
            )
        }
    }
}
