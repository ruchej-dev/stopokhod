package com.stopokhod.app.feature.workout

import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutSession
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

/** Swipe navigation between saved workout details. */
@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutDetailNavigationTest {
    private val store = WorkoutStateStore()
    private val controller = FakeWorkoutController(store)
    private val workouts = FakeWorkoutRepository()
    private val settings = FakeWorkoutSettings()
    private val clock = FixedClock()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = WorkoutViewModel(store, controller, workouts, settings, DebugRouteControls { }, clock)

    /** `uiState` is a WhileSubscribed flow: keep a collector alive so `.value` reflects updates. */
    private fun TestScope.active(viewModel: WorkoutViewModel): WorkoutViewModel {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }

    @Test
    fun `swiping through details follows the history list and stops at the ends`() =
        runTest {
            workouts.sessionsFlow.value =
                listOf(sampleSession(id = 3), sampleSession(id = 2), sampleSession(id = 1))
            val viewModel = active(viewModel())

            viewModel.openSession(2)
            assertEquals(
                2L,
                viewModel.uiState.value.detail
                    ?.id,
            )
            assertTrue(
                viewModel.uiState.value.detail
                    ?.hasPrevious == true,
            )
            assertTrue(
                viewModel.uiState.value.detail
                    ?.hasNext == true,
            )

            viewModel.showNextSession()
            assertEquals(
                1L,
                viewModel.uiState.value.detail
                    ?.id,
            )
            assertFalse(
                viewModel.uiState.value.detail
                    ?.hasNext == true,
            )
            viewModel.showNextSession()
            assertEquals(
                1L,
                viewModel.uiState.value.detail
                    ?.id,
            )

            viewModel.showPreviousSession()
            assertEquals(
                2L,
                viewModel.uiState.value.detail
                    ?.id,
            )
            viewModel.showPreviousSession()
            assertEquals(
                3L,
                viewModel.uiState.value.detail
                    ?.id,
            )
            assertFalse(
                viewModel.uiState.value.detail
                    ?.hasPrevious == true,
            )
            viewModel.showPreviousSession()
            assertEquals(
                3L,
                viewModel.uiState.value.detail
                    ?.id,
            )
        }

    @Test
    fun `rename after a swipe targets the session shown in details`() =
        runTest {
            workouts.sessionsFlow.value =
                listOf(sampleSession(id = 3), sampleSession(id = 2), sampleSession(id = 1))
            val viewModel = active(viewModel())

            viewModel.openSession(2)
            viewModel.showNextSession()
            val shownId =
                viewModel.uiState.value.detail
                    ?.id
            assertEquals(1L, shownId)
            viewModel.renameSession(shownId!!, "Evening loop")

            assertEquals(listOf(1L to "Evening loop"), workouts.renamed)
        }

    @Test
    fun `detail swipes stay inside the selected day when opened from the history screen`() =
        runTest {
            val day = LocalDate.of(2024, 5, 12)
            workouts.sessionsFlow.value =
                listOf(
                    sampleSession(id = 9),
                    sampleSession(id = 8),
                    sampleSession(id = 5),
                    sampleSession(id = 4),
                )
            workouts.workoutDaysFlow.value = mapOf(day to 2)
            workouts.sessionsByDate[day] = listOf(sampleSession(id = 5), sampleSession(id = 4))
            val viewModel = active(viewModel())

            viewModel.openHistory()
            viewModel.openSession(5)
            assertEquals(
                5L,
                viewModel.uiState.value.detail
                    ?.id,
            )
            assertFalse(
                viewModel.uiState.value.detail
                    ?.hasPrevious == true,
            )
            assertTrue(
                viewModel.uiState.value.detail
                    ?.hasNext == true,
            )

            viewModel.showNextSession()
            assertEquals(
                4L,
                viewModel.uiState.value.detail
                    ?.id,
            )
            assertFalse(
                viewModel.uiState.value.detail
                    ?.hasNext == true,
            )
            assertTrue(
                viewModel.uiState.value.detail
                    ?.hasPrevious == true,
            )
        }

    private fun sampleSession(id: Long) =
        WorkoutSession(
            id = id,
            startedAtEpochMs = 1_714_000_000_000L,
            endedAtEpochMs = 1_714_001_800_000L,
            activeDurationMs = 30 * 60_000L,
            steps = 4_000,
            distanceMeters = 3_000f,
            averageSpeedKmh = 6f,
            maxSpeedKmh = 7f,
            stepLengthCm = 75f,
            source = StepSourceType.STEP_COUNTER,
            kind = WorkoutKind.LAPS,
            lapLengthMeters = 400f,
            goalLaps = 10,
        )

    private class FixedClock : Clock {
        override fun today(): LocalDate = LocalDate.of(2024, 5, 15)

        override fun now(): Instant = Instant.parse("2024-05-15T12:00:00Z")

        override fun zone(): java.time.ZoneId = ZoneOffset.UTC
    }
}
