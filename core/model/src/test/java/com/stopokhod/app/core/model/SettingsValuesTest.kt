package com.stopokhod.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Value classes for the numeric settings: clamping at the boundary, non-finite input and the
 * invariant that every default is a legal value (docs/REFACTOR_PLAN.md R2.3).
 */
class SettingsValuesTest {
    @Test
    fun `goal clamps to the range`() {
        assertEquals(Goal.Range.first, Goal.of(0).steps)
        assertEquals(Goal.Range.first, Goal.of(-1).steps)
        assertEquals(12_000, Goal.of(12_000).steps)
        assertEquals(Goal.Range.endInclusive, Goal.of(Int.MAX_VALUE).steps)
    }

    @Test
    fun `weight clamps and rejects non-finite input`() {
        assertEquals(Weight.Range.start, Weight.of(10f).kilograms)
        assertEquals(Weight.Range.endInclusive, Weight.of(10_000f).kilograms)
        assertEquals(82f, Weight.of(82f).kilograms)
        assertEquals(Weight.Default, Weight.of(Float.NaN))
        assertEquals(Weight.Default, Weight.of(Float.POSITIVE_INFINITY))
    }

    @Test
    fun `step length clamps and rejects non-finite input`() {
        assertEquals(StepLength.Range.start, StepLength.of(0f).centimeters)
        assertEquals(StepLength.Range.endInclusive, StepLength.of(1_000f).centimeters)
        assertEquals(70f, StepLength.of(70f).centimeters)
        assertEquals(StepLength.Default, StepLength.of(Float.NaN))
    }

    @Test
    fun `value classes compare by their single value`() {
        assertEquals(Goal.of(5_000), Goal.of(5_000))
        assertEquals(Weight.of(70f), Weight.Default)
        assertEquals(StepLength.of(75f), StepLength.Default)
        assertEquals(Sensitivity.of(50), Sensitivity.Default)
    }

    @Test
    fun `every default is inside its range`() {
        assertTrue(Goal.Default.steps in Goal.Range)
        assertTrue(Weight.Default.kilograms in Weight.Range)
        assertTrue(StepLength.Default.centimeters in StepLength.Range)
        assertTrue(Sensitivity.Default.value in Sensitivity.Range)
    }
}
