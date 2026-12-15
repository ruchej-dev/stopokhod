package com.stopokhod.app.feature.workout

import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.workout.WorkoutStateStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** W14: the start plan survives a process restart through DataStore settings. */
@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutPlanPersistenceTest {
    private val store = WorkoutStateStore()
    private val controller = FakeWorkoutController(store)
    private val workouts = FakeWorkoutRepository()
    private val settings = FakeWorkoutSettings()
    private val clock = FixedPlanClock()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = WorkoutViewModel(store, controller, workouts, settings, DebugRouteControls { }, clock)

    private fun TestScope.active(viewModel: WorkoutViewModel): WorkoutViewModel {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }

    @Test
    fun `a new view model restores the saved plan`() =
        runTest {
            val saved =
                UserSettings(
                    lapLengthMeters = 350f,
                    workoutKind = WorkoutKind.LAPS,
                    workoutAutoLap = false,
                    workoutGoalLaps = 7,
                    workoutRecordRoute = true,
                    workoutUseGpsDistance = false,
                )
            val seeded = FakeWorkoutSettings(saved)
            val viewModel =
                WorkoutViewModel(store, controller, workouts, seeded, DebugRouteControls { }, clock)
            active(viewModel)

            val state = viewModel.uiState.value
            assertEquals(WorkoutKind.LAPS, state.kind)
            assertEquals("350", state.lapLengthInput)
            assertFalse(state.autoLap)
            assertEquals("7", state.goalLapsInput)
            assertTrue(state.recordRoute)
            assertFalse(state.useGpsDistance)
        }

    @Test
    fun `plan changes are persisted and survive a restart`() =
        runTest {
            val viewModel = active(viewModel())
            viewModel.selectKind(WorkoutKind.LAPS)
            viewModel.onLapLengthChange("350")
            viewModel.onAutoLapChange(false)
            viewModel.onGoalLapsChange("7")
            viewModel.onRecordRouteChange(true)

            assertEquals(listOf(350f), settings.lapLengthChanges)
            assertTrue(settings.planChanges.isNotEmpty())
            val last = settings.planChanges.last()
            assertEquals(WorkoutKind.LAPS, last.kind)
            assertFalse(last.autoLap)
            assertEquals(7, last.goalLaps)
            assertTrue(last.recordRoute)

            val restarted = active(viewModel())
            val state = restarted.uiState.value
            assertEquals(WorkoutKind.LAPS, state.kind)
            assertEquals("350", state.lapLengthInput)
            assertFalse(state.autoLap)
            assertEquals("7", state.goalLapsInput)
            assertTrue(state.recordRoute)
        }

    @Test
    fun `a cleared goal is persisted as no goal`() =
        runTest {
            val viewModel = active(viewModel())
            viewModel.selectKind(WorkoutKind.LAPS)
            viewModel.onGoalLapsChange("")

            assertEquals(null, settings.planChanges.last().goalLaps)
            val restarted = active(viewModel())
            assertEquals("", restarted.uiState.value.goalLapsInput)
            assertFalse(restarted.uiState.value.goalLapsInvalid)
        }

    @Test
    fun `a plan save failure is exposed in the state`() =
        runTest {
            settings.failPlan = true
            val viewModel = active(viewModel())

            viewModel.onAutoLapChange(false)

            assertTrue(viewModel.uiState.value.planSaveFailed)
            assertFalse(viewModel.uiState.value.autoLap)
        }

    private class FixedPlanClock : Clock {
        override fun today(): LocalDate = LocalDate.of(2024, 5, 15)

        override fun now(): Instant = Instant.parse("2024-05-15T12:00:00Z")

        override fun zone(): java.time.ZoneId = ZoneOffset.UTC
    }
}
