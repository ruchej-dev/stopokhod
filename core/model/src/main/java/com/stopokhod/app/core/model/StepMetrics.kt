package com.stopokhod.app.core.model

import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.Weight
import kotlin.math.roundToInt

/**
 * Numbers the Today screen shows, derived from the step count and the user's settings.
 *
 * Everything is precomputed here so that no composable multiplies, divides or rounds anything
 * (docs/AUDIT.md A4).
 */
data class StepMetrics(
    val steps: Int,
    val distanceKm: Float,
    val caloriesKcal: Int,
    /** Share of the daily goal: 0..1, and above 1 once the goal is exceeded. */
    val progress: Float,
    /** [progress] in whole percent, already rounded for display. */
    val percent: Int,
)

/**
 * Turns steps into distance, energy and goal progress (docs/AUDIT.md A4, A5).
 *
 * Pure and free of Android types, so it is unit-tested directly. The calorie figure is a deliberate
 * rough estimate: the app knows neither height, age nor sex, so anything more precise would be
 * false precision (docs/AUDIT.md L4).
 */
class CalculateMetrics {
    fun of(
        steps: Int,
        goal: Goal,
        weight: Weight,
        stepLength: StepLength,
    ): StepMetrics {
        val safeSteps = steps.coerceAtLeast(0)
        val distanceKm = safeSteps * stepLength.centimeters / CENTIMETERS_PER_KM
        val calories = distanceKm * weight.kilograms * CALORIES_PER_KG_KM
        val progress = safeSteps.toFloat() / goal.steps

        return StepMetrics(
            steps = safeSteps,
            distanceKm = distanceKm,
            caloriesKcal = calories.roundToInt(),
            progress = progress,
            percent = (progress * PERCENT).roundToInt(),
        )
    }

    private companion object {
        const val CENTIMETERS_PER_KM = 100_000f

        /** Roughly 0.5 kcal per kilogram of body weight per kilometre walked. */
        const val CALORIES_PER_KG_KM = 0.5f

        const val PERCENT = 100
    }
}
