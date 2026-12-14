package com.stopokhod.app.widget

import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.Weight
import org.junit.Assert.assertEquals
import org.junit.Test

class StepsWidgetDataTest {
    private val weight = Weight.of(70f)
    private val stepLength = StepLength.of(75f)

    @Test
    fun `today progress is mapped from steps and goal`() {
        val data = StepsWidgetData.from(steps = 7_500, goal = Goal.of(10_000), weight, stepLength)

        assertEquals(7_500, data.steps)
        assertEquals(10_000, data.goalSteps)
        assertEquals(0.75f, data.progress, TOLERANCE)
        assertEquals(75, data.percent)
        assertEquals(5.625f, data.distanceKm, TOLERANCE)
        assertEquals(197, data.caloriesKcal)
    }

    @Test
    fun `exceeding the goal clamps the ring but keeps the real percent`() {
        val data = StepsWidgetData.from(steps = 12_000, goal = Goal.of(10_000), weight, stepLength)

        assertEquals(1f, data.progress, TOLERANCE)
        assertEquals(120, data.percent)
    }

    @Test
    fun `zero steps produce an empty ring`() {
        val data = StepsWidgetData.from(steps = 0, goal = Goal.of(10_000), weight, stepLength)

        assertEquals(0f, data.progress, TOLERANCE)
        assertEquals(0, data.percent)
        assertEquals(0f, data.distanceKm, TOLERANCE)
        assertEquals(0, data.caloriesKcal)
    }

    @Test
    fun `negative input is clamped to zero steps`() {
        val data = StepsWidgetData.from(steps = -50, goal = Goal.of(10_000), weight, stepLength)

        assertEquals(0, data.steps)
        assertEquals(0f, data.progress, TOLERANCE)
    }

    private companion object {
        const val TOLERANCE = 0.001f
    }
}
