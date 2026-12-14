package com.stopokhod.app.ui.today

import com.stopokhod.app.data.Goal
import com.stopokhod.app.data.Sensitivity
import com.stopokhod.app.data.StepDay
import com.stopokhod.app.data.StepLength
import com.stopokhod.app.data.StepSourceType
import com.stopokhod.app.data.Weight
import com.stopokhod.app.domain.CalculateMetrics
import com.stopokhod.app.domain.UserSettings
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
