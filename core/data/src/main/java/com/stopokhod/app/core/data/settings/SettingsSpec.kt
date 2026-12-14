package com.stopokhod.app.core.data.settings

import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.Weight
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Single source of truth for the numeric settings shared by the settings screen and the
 * repository (docs/AUDIT.md L3, L4).
 *
 * The value classes ([Goal], [Weight], [StepLength], [Sensitivity]) own the valid range; this spec
 * adds what only a slider needs — the step between allowed values and the number of decimals to
 * display. Labels and descriptions stay in the UI layer because they are localized copy.
 */
object SettingsSpec {
    val goal = NumberSetting(Goal.Range, step = 500, decimals = 0)

    val weight = NumberSetting(Weight.Range, step = 1f, decimals = 0)

    val stepLength = NumberSetting(StepLength.Range, step = 1f, decimals = 0)

    val sensitivity = NumberSetting(Sensitivity.Range, step = 1, decimals = 0)
}

/**
 * One numeric setting as the UI needs it: allowed range, step and display precision.
 *
 * The range is validated against [step] because a range that is not a whole number of steps makes
 * a slider produce off-grid values (the previous sliders offered 1 017 instead of 1 000 — L4).
 */
data class NumberSetting(
    val range: ClosedFloatingPointRange<Float>,
    val step: Float,
    val decimals: Int,
) {
    init {
        require(step > 0f) { "Step must be positive, was $step" }
        require(range.endInclusive > range.start) { "Range must be ascending, was $range" }
        require(decimals >= 0) { "Decimals must not be negative, was $decimals" }

        val width = range.endInclusive - range.start
        require(abs(width / step - (width / step).roundToInt()) < GRID_TOLERANCE) {
            "Range $range is not a whole number of $step steps"
        }
    }

    /** Number of equal steps between the ends of [range]; the allowed values are [intervals] + 1. */
    val intervals: Int = ((range.endInclusive - range.start) / step).roundToInt()

    /**
     * Value for Compose `Slider.steps`, which counts the ticks *between* the ends, not the
     * intervals: the ends are always ticks, so it is one less than [intervals]. Passing
     * [intervals] here silently breaks the grid and produces values like 16 237 instead of
     * multiples of 500.
     */
    val sliderSteps: Int = intervals - 1

    constructor(
        range: IntRange,
        step: Int,
        decimals: Int = 0,
    ) : this(range.start.toFloat()..range.endInclusive.toFloat(), step.toFloat(), decimals)

    private companion object {
        const val GRID_TOLERANCE = 1e-3f
    }
}
