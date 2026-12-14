package com.stopokhod.app.core.data.settings

import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.Weight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * The spec is the single place a slider gets its range and step from, so it must agree with the
 * value classes that validate the same numbers (docs/AUDIT.md L3, L4).
 */
class SettingsSpecTest {
    @Test
    fun `the slider ranges are the ranges the repository enforces`() {
        assertEquals(Goal.Range.first.toFloat(), SettingsSpec.goal.range.start)
        assertEquals(Goal.Range.endInclusive.toFloat(), SettingsSpec.goal.range.endInclusive)
        assertEquals(Weight.Range, SettingsSpec.weight.range)
        assertEquals(StepLength.Range, SettingsSpec.stepLength.range)
        assertEquals(Sensitivity.Range.first.toFloat(), SettingsSpec.sensitivity.range.start)
        assertEquals(Sensitivity.Range.last.toFloat(), SettingsSpec.sensitivity.range.endInclusive)
    }

    @Test
    fun `every range is a whole number of steps`() {
        assertEquals(58, SettingsSpec.goal.intervals)
        assertEquals(170, SettingsSpec.weight.intervals)
        assertEquals(80, SettingsSpec.stepLength.intervals)
        assertEquals(99, SettingsSpec.sensitivity.intervals)
    }

    @Test
    fun `the slider ticks divide the range into whole steps`() {
        listOf(SettingsSpec.goal, SettingsSpec.weight, SettingsSpec.stepLength, SettingsSpec.sensitivity).forEach {
            // Compose Slider draws ends plus `sliderSteps` ticks between them.
            assertEquals(it.intervals - 1, it.sliderSteps)
            assertEquals(
                (it.sliderSteps + 1) * it.step,
                it.range.endInclusive - it.range.start,
                1e-3f,
            )
        }
    }

    @Test
    fun `the defaults are reachable through their sliders`() {
        assertOnGrid(Goal.Default.steps.toFloat(), SettingsSpec.goal)
        assertOnGrid(Weight.Default.kilograms, SettingsSpec.weight)
        assertOnGrid(StepLength.Default.centimeters, SettingsSpec.stepLength)
        assertOnGrid(Sensitivity.Default.value.toFloat(), SettingsSpec.sensitivity)
    }

    private fun assertOnGrid(
        value: Float,
        spec: NumberSetting,
    ) {
        val stepsFromStart = (value - spec.range.start) / spec.step
        assertEquals(
            "value $value is off the ${spec.step} grid",
            stepsFromStart.toInt().toFloat(),
            stepsFromStart,
            1e-3f,
        )
    }

    @Test
    fun `a range that is not a whole number of steps is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            NumberSetting(1_000f..30_000f, step = 517f, decimals = 0)
        }
    }

    @Test
    fun `a non-positive step is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            NumberSetting(1_000f..30_000f, step = 0f, decimals = 0)
        }
    }

    @Test
    fun `a descending range is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            NumberSetting(120f..40f, step = 1f, decimals = 0)
        }
    }
}
