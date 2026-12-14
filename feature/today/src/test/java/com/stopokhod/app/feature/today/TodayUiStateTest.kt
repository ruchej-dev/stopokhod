package com.stopokhod.app.feature.today

import com.stopokhod.app.core.model.CalculateMetrics
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TodayUiStateTest {
    private val today = LocalDate.of(2024, 5, 15)
    private val metrics = CalculateMetrics()
    private val settings =
        UserSettings(
            goal = Goal.of(10_000),
            weight = Weight.of(70f),
            stepLength = StepLength.of(75f),
            sensitivity = Sensitivity.Default,
        )

    @Test
    fun `the state carries the derived metrics`() {
        val state =
            TodayUiState.from(
                today = StepDay(today, 2_500),
                settings = settings,
                source = StepSourceType.STEP_COUNTER,
                hasAnySource = true,
                metrics = metrics,
            )

        assertEquals(2_500, state.steps)
        assertEquals(10_000, state.goal.steps)
        assertEquals(0.25f, state.progress, TOLERANCE)
        assertEquals(25, state.percent)
        assertEquals(1.875f, state.distanceKm, TOLERANCE)
        assertEquals(66, state.caloriesKcal)
        assertEquals(StepSourceType.STEP_COUNTER, state.source)
        assertTrue(state.hasAnySource)
    }

    @Test
    fun `a device without a step source says so`() {
        val state =
            TodayUiState.from(
                today = StepDay(today, 0),
                settings = settings,
                source = StepSourceType.NONE,
                hasAnySource = false,
                metrics = metrics,
            )

        assertFalse(state.hasAnySource)
        assertEquals(0, state.percent)
    }

    private companion object {
        const val TOLERANCE = 0.0001f
    }
}
