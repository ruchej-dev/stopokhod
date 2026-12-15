package com.stopokhod.app.feature.today

import com.stopokhod.app.core.model.CalculateMetrics
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.TrackingFailure
import com.stopokhod.app.core.model.TrackingState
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
    fun `the state carries the derived metrics and the running source`() {
        val state =
            TodayUiState.from(
                today = StepDay(today, 2_500),
                settings = settings,
                tracking = TrackingState.Running(StepSourceType.STEP_COUNTER),
                metrics = metrics,
            )

        assertEquals(2_500, state.steps)
        assertEquals(10_000, state.goal.steps)
        assertEquals(0.25f, state.progress, TOLERANCE)
        assertEquals(25, state.percent)
        assertEquals(1.875f, state.distanceKm, TOLERANCE)
        assertEquals(66, state.caloriesKcal)
        assertEquals(TrackingState.Running(StepSourceType.STEP_COUNTER), state.tracking)
    }

    @Test
    fun `a device without a step source keeps a distinct no-sensor state`() {
        val state =
            TodayUiState.from(
                today = StepDay(today, 0),
                settings = settings,
                tracking = TrackingState.NoSensor,
                metrics = metrics,
            )

        assertEquals(TrackingState.NoSensor, state.tracking)
        assertEquals(0, state.percent)
    }

    @Test
    fun `a failed start stays distinct from no sensor and permission states`() {
        val state =
            TodayUiState.from(
                today = StepDay(today, 0),
                settings = settings,
                tracking = TrackingState.Failed(TrackingFailure.START_REJECTED),
                metrics = metrics,
            )

        assertEquals(TrackingState.Failed(TrackingFailure.START_REJECTED), state.tracking)
    }

    @Test
    fun `goal reached is derived from the steps and carries the streak`() {
        val reached =
            TodayUiState.from(
                today = StepDay(today, 10_500),
                settings = settings,
                tracking = TrackingState.Running(StepSourceType.STEP_COUNTER),
                metrics = metrics,
                streakDays = 4,
            )
        val almost =
            TodayUiState.from(
                today = StepDay(today, 9_999),
                settings = settings,
                tracking = TrackingState.Running(StepSourceType.STEP_COUNTER),
                metrics = metrics,
                streakDays = 2,
            )

        assertTrue(reached.goalReached)
        assertEquals(4, reached.streakDays)
        assertFalse(almost.goalReached)
        assertEquals(2, almost.streakDays)
    }

    private companion object {
        const val TOLERANCE = 0.0001f
    }
}
