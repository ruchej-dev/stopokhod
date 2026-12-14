package com.stopokhod.app.core.model

import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.Weight
import org.junit.Assert.assertEquals
import org.junit.Test

class CalculateMetricsTest {
    private val metrics = CalculateMetrics()

    @Test
    fun `distance is the step length times the step count`() {
        val result =
            metrics.of(
                steps = 10_000,
                goal = Goal.of(10_000),
                weight = Weight.of(70f),
                stepLength = StepLength.of(75f),
            )

        assertEquals(7.5f, result.distanceKm, TOLERANCE)
        assertEquals(10_000, result.steps)
    }

    @Test
    fun `calories are a rough estimate from distance and weight`() {
        val result =
            metrics.of(
                steps = 10_000,
                goal = Goal.of(10_000),
                weight = Weight.of(70f),
                stepLength = StepLength.of(75f),
            )

        // 7.5 km × 70 kg × 0.5 kcal, rounded to whole kilocalories.
        assertEquals(263, result.caloriesKcal)
    }

    @Test
    fun `progress and percent follow the goal`() {
        val result =
            metrics.of(
                steps = 2_500,
                goal = Goal.of(10_000),
                weight = Weight.Default,
                stepLength = StepLength.Default,
            )

        assertEquals(0.25f, result.progress, TOLERANCE)
        assertEquals(25, result.percent)
    }

    @Test
    fun `exceeding the goal is reported honestly`() {
        val result =
            metrics.of(
                steps = 15_000,
                goal = Goal.of(10_000),
                weight = Weight.Default,
                stepLength = StepLength.Default,
            )

        assertEquals(1.5f, result.progress, TOLERANCE)
        assertEquals(150, result.percent)
    }

    @Test
    fun `the largest allowed values stay finite`() {
        val result =
            metrics.of(
                steps = 30_000,
                goal = Goal.of(1_000),
                weight = Weight.of(200f),
                stepLength = StepLength.of(120f),
            )

        assertEquals(36f, result.distanceKm, TOLERANCE)
        assertEquals(3_600, result.caloriesKcal)
        assertEquals(30f, result.progress, TOLERANCE)
        assertEquals(3_000, result.percent)
    }

    @Test
    fun `zero steps produce zero metrics`() {
        val result =
            metrics.of(
                steps = 0,
                goal = Goal.of(10_000),
                weight = Weight.Default,
                stepLength = StepLength.Default,
            )

        assertEquals(0, result.steps)
        assertEquals(0f, result.distanceKm, TOLERANCE)
        assertEquals(0, result.caloriesKcal)
        assertEquals(0f, result.progress, TOLERANCE)
        assertEquals(0, result.percent)
    }

    @Test
    fun `a negative count is treated as zero`() {
        val result =
            metrics.of(
                steps = -5,
                goal = Goal.of(10_000),
                weight = Weight.Default,
                stepLength = StepLength.Default,
            )

        assertEquals(0, result.steps)
        assertEquals(0f, result.distanceKm, TOLERANCE)
    }

    private companion object {
        const val TOLERANCE = 0.0001f
    }
}
