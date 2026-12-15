package com.stopokhod.app.feature.workout

import app.cash.turbine.test
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.DistanceUnit
import com.stopokhod.app.core.model.LapMeasureState
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.TrackingFailure
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutPlan
import com.stopokhod.app.core.model.WorkoutPlanSpec
import com.stopokhod.app.core.model.WorkoutSession
import com.stopokhod.app.core.model.WorkoutState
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutViewModelTest {
    private val store = WorkoutStateStore()
    private val controller = FakeWorkoutController(store)
    private val workouts = FakeWorkoutRepository()
    private val settings = FakeWorkoutSettings()
    private val clock = FixedWorkoutClock()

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
    fun `the state combines the live session, settings and history`() =
        runTest {
            settings.setStepLength(80f)
            workouts.sessionsFlow.value = listOf(sampleSession(id = 3))

            viewModel().uiState.test {
                val state = awaitItem()
                assertEquals(listOf(3L), state.history.map { it.id })
                assertEquals(80f, state.stepLengthCm, 0.01f)
                assertNull(state.active)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `an active workout flows into the state`() =
        runTest {
            val viewModel = viewModel()
            store.setWorkout(activeWorkout(steps = 1_500, meters = 1_125f))

            viewModel.uiState.test {
                val state = awaitItem()
                assertEquals(1_500, state.active?.steps)
                assertEquals(1.125f, state.active?.distanceKm ?: 0f, 0.001f)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `the default plan is a free workout`() =
        runTest {
            viewModel().uiState.test {
                val state = awaitItem()
                assertEquals(WorkoutKind.FREE, state.kind)
                assertEquals("400", state.lapLengthInput)
                assertEquals("10", state.goalLapsInput)
                assertTrue(state.autoLap)
                assertTrue(state.canStart)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `start uses the default free plan`() =
        runTest {
            viewModel().startWorkout()

            assertEquals(listOf(WorkoutPlan(kind = WorkoutKind.FREE)), controller.startedPlans)
            assertEquals(1, controller.failuresDismissed)
        }

    @Test
    fun `start sends the lap plan with length auto lap and goal`() =
        runTest {
            val viewModel = active(viewModel())
            viewModel.selectKind(WorkoutKind.LAPS)
            viewModel.onLapLengthChange("300")
            viewModel.onAutoLapChange(true)
            viewModel.onGoalLapsChange("7")

            viewModel.startWorkout()

            assertEquals(
                listOf(
                    WorkoutPlan(
                        kind = WorkoutKind.LAPS,
                        lapLengthMeters = 300f,
                        autoLap = true,
                        goalLaps = 7,
                    ),
                ),
                controller.startedPlans,
            )
        }

    @Test
    fun `a lap plan without a goal is allowed`() =
        runTest {
            val viewModel = active(viewModel())
            viewModel.selectKind(WorkoutKind.LAPS)
            viewModel.onGoalLapsChange("")

            assertTrue(viewModel.uiState.value.canStart)
            viewModel.startWorkout()

            assertNull(controller.startedPlans.single().goalLaps)
        }

    @Test
    fun `an invalid lap length blocks starting and marks the field`() =
        runTest {
            val viewModel = active(viewModel())
            viewModel.selectKind(WorkoutKind.LAPS)
            viewModel.onLapLengthChange("10")

            assertTrue(viewModel.uiState.value.lapLengthInvalid)
            assertFalse(viewModel.uiState.value.canStart)

            viewModel.startWorkout()

            assertTrue(controller.startedPlans.isEmpty())
        }

    @Test
    fun `an invalid goal blocks starting and marks the field`() =
        runTest {
            val viewModel = active(viewModel())
            viewModel.selectKind(WorkoutKind.LAPS)
            viewModel.onGoalLapsChange("0")

            assertTrue(viewModel.uiState.value.goalLapsInvalid)
            assertFalse(viewModel.uiState.value.canStart)

            viewModel.startWorkout()

            assertTrue(controller.startedPlans.isEmpty())
        }

    @Test
    fun `lap length and goal inputs accept at most three digits`() =
        runTest {
            val viewModel = active(viewModel())
            viewModel.selectKind(WorkoutKind.LAPS)

            viewModel.onLapLengthChange("1234")
            viewModel.onGoalLapsChange("12345")

            assertEquals("123", viewModel.uiState.value.lapLengthInput)
            assertEquals("123", viewModel.uiState.value.goalLapsInput)
        }

    @Test
    fun `route recording and GPS distance are off by default and flow into the plan`() =
        runTest {
            val viewModel = active(viewModel())
            assertFalse(viewModel.uiState.value.recordRoute)
            assertFalse(viewModel.uiState.value.useGpsDistance)

            viewModel.onRecordRouteChange(true)
            viewModel.onUseGpsDistanceChange(true)
            viewModel.startWorkout()

            assertEquals(
                WorkoutPlan(
                    kind = WorkoutKind.FREE,
                    recordRoute = true,
                    useGpsDistance = true,
                ),
                controller.startedPlans.single(),
            )
        }

    @Test
    fun `turning the route off resets the GPS distance switch`() =
        runTest {
            val viewModel = active(viewModel())
            viewModel.onRecordRouteChange(true)
            viewModel.onUseGpsDistanceChange(true)

            viewModel.onRecordRouteChange(false)

            assertFalse(viewModel.uiState.value.useGpsDistance)
            viewModel.startWorkout()
            assertFalse(controller.startedPlans.single().recordRoute)
            assertFalse(controller.startedPlans.single().useGpsDistance)
        }

    @Test
    fun `laps mode ignores the GPS distance switch but can still record the route`() =
        runTest {
            val viewModel = active(viewModel())
            viewModel.onRecordRouteChange(true)
            viewModel.onUseGpsDistanceChange(true)
            viewModel.selectKind(WorkoutKind.LAPS)
            viewModel.onLapLengthChange("400")
            viewModel.onGoalLapsChange("10")

            assertFalse(viewModel.uiState.value.useGpsDistance)
            viewModel.onUseGpsDistanceChange(true)
            assertFalse(viewModel.uiState.value.useGpsDistance)

            viewModel.startWorkout()

            val plan = controller.startedPlans.single()
            assertEquals(WorkoutKind.LAPS, plan.kind)
            assertTrue(plan.recordRoute)
            assertFalse(plan.useGpsDistance)
        }

    @Test
    fun `the default lap length matches the shared spec`() =
        runTest {
            viewModel().uiState.test {
                val state = awaitItem()
                assertEquals(
                    WorkoutPlanSpec.DEFAULT_LAP_LENGTH_METERS.toInt().toString(),
                    state.lapLengthInput,
                )
                assertEquals(WorkoutPlanSpec.DEFAULT_GOAL_LAPS.toString(), state.goalLapsInput)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `session controls reach the controller`() {
        val viewModel = viewModel()

        viewModel.pause()
        viewModel.resume()
        viewModel.lap()
        viewModel.finishWorkout()

        assertEquals(1, controller.pauses)
        assertEquals(1, controller.resumes)
        assertEquals(1, controller.laps)
        assertEquals(1, controller.finishes)
    }

    @Test
    fun `a failed start is exposed as the failure reason`() =
        runTest {
            store.setWorkout(WorkoutState.Failed(TrackingFailure.MISSING_PERMISSION))

            viewModel().uiState.test {
                assertEquals(TrackingFailure.MISSING_PERMISSION, awaitItem().failure)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `selecting a history item opens its detail and closing removes it`() =
        runTest {
            workouts.sessionsFlow.value = listOf(sampleSession(id = 7))
            val viewModel = viewModel()

            viewModel.uiState.test {
                assertNull(awaitItem().detail)
                viewModel.openSession(7)
                assertEquals(7L, awaitItem().detail?.id)
                viewModel.closeSession()
                assertNull(awaitItem().detail)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a just-finished session opens its detail and clears the event`() =
        runTest {
            workouts.sessionsFlow.value = listOf(sampleSession(id = 9))
            val viewModel = viewModel()

            viewModel.uiState.test {
                awaitItem()
                store.setFinishedSessionId(9L)
                assertTrue(awaitItem().detail?.id == 9L)
                cancelAndIgnoreRemainingEvents()
            }
            assertNull(store.finishedSessionId.value)
        }

    @Test
    fun `moving a session to trash removes it from history and closes its detail`() =
        runTest {
            workouts.sessionsFlow.value = listOf(sampleSession(id = 7), sampleSession(id = 8))
            val viewModel = active(viewModel())
            viewModel.openSession(7)
            assertEquals(
                7L,
                viewModel.uiState.value.detail
                    ?.id,
            )

            viewModel.deleteSession(7)

            assertEquals(listOf(7L), workouts.movedIds)
            assertEquals(
                listOf(8L),
                viewModel.uiState.value.history
                    .map { it.id },
            )
            assertNull(viewModel.uiState.value.detail)
            assertFalse(viewModel.uiState.value.trashFailed)
            assertEquals(listOf(7L), workouts.trashFlow.value.map { it.id })
        }

    @Test
    fun `a failed move to trash keeps the session open and reports the failure`() =
        runTest {
            workouts.sessionsFlow.value = listOf(sampleSession(id = 7))
            workouts.failDelete = true
            val viewModel = active(viewModel())
            viewModel.openSession(7)

            viewModel.deleteSession(7)

            assertTrue(viewModel.uiState.value.trashFailed)
            assertEquals(
                7L,
                viewModel.uiState.value.detail
                    ?.id,
            )
            assertEquals(
                listOf(7L),
                viewModel.uiState.value.history
                    .map { it.id },
            )
        }

    @Test
    fun `the saved corrected lap length pre-fills the plan input`() =
        runTest {
            settings.setLapLengthMeters(385f)
            val viewModel = viewModel()

            viewModel.uiState.test {
                assertEquals("385", awaitItem().lapLengthInput)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `lap measurement controls reach the controller`() {
        val viewModel = viewModel()

        viewModel.startLapMeasurement()
        viewModel.pauseLapMeasurement()
        viewModel.resumeLapMeasurement()
        viewModel.finishLapMeasurement()
        viewModel.cancelLapMeasurement()

        assertEquals(1, controller.measureStarts)
        assertEquals(1, controller.measurePauses)
        assertEquals(1, controller.measureResumes)
        assertEquals(1, controller.measureFinishes)
        assertEquals(1, controller.measureCancels)
    }

    @Test
    fun `an active measurement flows into the state with pause and distance`() =
        runTest {
            val viewModel = active(viewModel())
            store.setLapMeasure(
                LapMeasureState.Active(
                    elapsedMs = 90_000L,
                    distanceMeters = 384.6f,
                    speedKmh = 5.2f,
                    paused = true,
                    pointCount = 42,
                ),
            )

            val measure = viewModel.uiState.value.measure
            assertEquals(true, measure?.active)
            assertEquals(true, measure?.paused)
            assertEquals(384.6f, measure?.distanceMeters ?: 0f, 0.001f)
            assertEquals(42, measure?.pointCount)
        }

    @Test
    fun `applying a measured lap length rounds it saves the setting and closes the result`() =
        runTest {
            val viewModel = active(viewModel())
            viewModel.selectKind(WorkoutKind.LAPS)
            store.setLapMeasure(
                LapMeasureState.Finished(
                    distanceMeters = 384.6f,
                    durationMs = 185_000L,
                    route = emptyList(),
                ),
            )

            viewModel.applyMeasuredLapLength()

            assertEquals("385", viewModel.uiState.value.lapLengthInput)
            assertEquals(listOf(385f), settings.lapLengthChanges)
            assertEquals(1, controller.measureAcknowledges)
            assertNull(viewModel.uiState.value.measure)
        }

    @Test
    fun `an out-of-range measurement is not applied`() =
        runTest {
            val viewModel = active(viewModel())
            viewModel.selectKind(WorkoutKind.LAPS)
            viewModel.onLapLengthChange("400")
            store.setLapMeasure(
                LapMeasureState.Finished(
                    distanceMeters = 12f,
                    durationMs = 10_000L,
                ),
            )

            viewModel.applyMeasuredLapLength()

            assertEquals("400", viewModel.uiState.value.lapLengthInput)
            assertEquals(listOf(400f), settings.lapLengthChanges)
            assertEquals(0, controller.measureAcknowledges)
            assertEquals(
                false,
                viewModel.uiState.value.measure
                    ?.canApply,
            )
        }

    @Test
    fun `a failed measurement is exposed as a failure reason`() =
        runTest {
            val viewModel = viewModel()
            store.setLapMeasure(LapMeasureState.Failed(TrackingFailure.MISSING_PERMISSION))

            viewModel.uiState.test {
                assertEquals(TrackingFailure.MISSING_PERMISSION, awaitItem().measure?.failure)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a failed lap length save keeps the applied input and reports the failure`() =
        runTest {
            settings.failLapLength = true
            val viewModel = active(viewModel())
            viewModel.selectKind(WorkoutKind.LAPS)
            store.setLapMeasure(
                LapMeasureState.Finished(
                    distanceMeters = 384.4f,
                    durationMs = 180_000L,
                ),
            )

            viewModel.applyMeasuredLapLength()

            assertEquals("384", viewModel.uiState.value.lapLengthInput)
            assertTrue(viewModel.uiState.value.lapLengthSaveFailed)
        }

    @Test
    fun `distance unit changes are persisted and reflected in the state`() =
        runTest {
            val vm = active(viewModel())

            vm.setDistanceUnit(DistanceUnit.METERS)

            assertEquals(listOf(DistanceUnit.METERS), settings.distanceUnitChanges)
            assertEquals(DistanceUnit.METERS, vm.uiState.value.distanceUnit)
            assertFalse(vm.uiState.value.distanceUnitSaveFailed)

            settings.failDistanceUnit = true
            vm.setDistanceUnit(DistanceUnit.KM)
            assertTrue(vm.uiState.value.distanceUnitSaveFailed)
        }

    @Test
    fun `renaming a session reaches the repository and failures are exposed`() =
        runTest {
            workouts.sessionsFlow.value = listOf(sampleSession(id = 3))
            val vm = active(viewModel())
            vm.openSession(3)

            vm.renameSession(3, "  Evening loop  ")

            assertEquals(listOf(3L to "Evening loop"), workouts.renamed)
            assertEquals(
                "Evening loop",
                vm.uiState.value.detail
                    ?.summary
                    ?.name,
            )

            workouts.failRename = true
            vm.renameSession(3, "Another")
            assertTrue(vm.uiState.value.renameFailed)
        }

    @Test
    fun `history opens on the latest workout month and loads its latest day`() =
        runTest {
            val may10 = LocalDate.of(2024, 5, 10)
            val april20 = LocalDate.of(2024, 4, 20)
            workouts.workoutDaysFlow.value = mapOf(april20 to 1, may10 to 2)
            workouts.sessionsByDate[may10] = listOf(sampleSession(id = 8), sampleSession(id = 9))
            val vm = active(viewModel())

            vm.openHistory()

            val history = vm.uiState.value.historyScreen!!
            assertEquals(YearMonth.of(2024, 5), history.month)
            assertEquals(may10, history.selectedDate)
            assertEquals(listOf(8L, 9L), history.selectedSessions.map { it.id })
            assertEquals(3, history.totalCount)
            assertFalse(history.canGoNextMonth)
        }

    @Test
    fun `history month navigation is bounded by the current month and loads selected day`() =
        runTest {
            val may10 = LocalDate.of(2024, 5, 10)
            val april20 = LocalDate.of(2024, 4, 20)
            workouts.workoutDaysFlow.value = mapOf(april20 to 1, may10 to 1)
            workouts.sessionsByDate[april20] = listOf(sampleSession(id = 4))
            val vm = active(viewModel())
            vm.openHistory()

            vm.showNextHistoryMonth()
            assertEquals(
                YearMonth.of(2024, 5),
                vm.uiState.value.historyScreen
                    ?.month,
            )

            vm.showPreviousHistoryMonth()
            val april = vm.uiState.value.historyScreen!!
            assertEquals(YearMonth.of(2024, 4), april.month)
            assertEquals(april20, april.selectedDate)
            assertEquals(listOf(4L), april.selectedSessions.map { it.id })
            assertTrue(april.canGoNextMonth)

            vm.closeHistory()
            assertNull(vm.uiState.value.historyScreen)
        }

    @Test
    fun `history total comes from all workout days and recent history from recent sessions`() =
        runTest {
            workouts.sessionsFlow.value = listOf(sampleSession(id = 3))
            workouts.workoutDaysFlow.value =
                mapOf(LocalDate.of(2024, 4, 20) to 1, LocalDate.of(2024, 5, 10) to 2)
            val vm = active(viewModel())

            assertEquals(3, vm.uiState.value.historyTotal)
            assertEquals(
                listOf(3L),
                vm.uiState.value.history
                    .map { it.id },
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

    private fun activeWorkout(
        steps: Int,
        meters: Float,
    ) = WorkoutState.Active(
        elapsedMs = 60_000L,
        steps = steps,
        distanceMeters = meters,
        speedKmh = 4.5f,
        cadenceSpm = 100,
        metersPerMinute = 75f,
        maxSpeedKmh = 5.1f,
        paused = false,
        laps = emptyList(),
        currentLapIndex = 1,
        currentLapDurationMs = 60_000L,
        currentLapDistanceMeters = meters,
        samples = emptyList(),
        kind = WorkoutKind.LAPS,
        lapLengthMeters = 400f,
        autoLap = true,
        goalLaps = 10,
        goalReached = false,
        stepLengthCm = 75f,
        source = StepSourceType.STEP_DETECTOR,
    )

    private class FixedWorkoutClock : Clock {
        override fun today(): LocalDate = LocalDate.of(2024, 5, 15)

        override fun now(): Instant = Instant.parse("2024-05-15T12:00:00Z")

        override fun zone(): java.time.ZoneId = ZoneOffset.UTC
    }
}
