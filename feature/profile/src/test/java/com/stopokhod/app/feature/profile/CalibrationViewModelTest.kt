package com.stopokhod.app.feature.profile

import app.cash.turbine.test
import com.stopokhod.app.core.model.CalibrationRunState
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.TrackingFailure
import com.stopokhod.app.core.model.UserSettings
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CalibrationViewModelTest {
    private val store = WorkoutStateStore()
    private val controller = FakeCalibrationController()
    private val settings = FakeCalibrationSettings()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = CalibrationViewModel(settings, store, controller)

    /** `uiState` is a WhileSubscribed flow: keep a collector alive so `.value` reflects updates. */
    private fun TestScope.active(viewModel: CalibrationViewModel): CalibrationViewModel {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }

    @Test
    fun `the default state offers 100 meters and the default step length`() =
        runTest {
            viewModel().uiState.test {
                val state = awaitItem()
                assertEquals("100", state.distanceInput)
                assertEquals(StepLength.Default.centimeters, state.defaultStepLengthCm, 0.01f)
                assertTrue(state.isDefault)
                assertFalse(state.running)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `startRound validates the distance and starts counting`() =
        runTest {
            val viewModel = active(viewModel())
            viewModel.onDistanceChange("5")
            assertTrue(viewModel.uiState.value.distanceInvalid)

            viewModel.startRound()
            assertEquals(0, controller.calibrationStarts)

            viewModel.onDistanceChange("100")
            viewModel.startRound()
            assertEquals(1, controller.calibrationStarts)
        }

    @Test
    fun `a finished run adds a valid round and consumes the event`() =
        runTest {
            val viewModel = active(viewModel())
            store.setCalibration(CalibrationRunState.Finished(steps = 132, elapsedMs = 60_000L))

            val state = viewModel.uiState.value

            assertEquals(1, state.rounds.size)
            assertEquals(132, state.rounds.single().steps)
            assertEquals(75.76f, state.rounds.single().stepLengthCm, 0.01f)
            assertEquals(1, controller.calibrationAcknowledges)
        }

    @Test
    fun `a run without steps shows the no-steps error`() =
        runTest {
            val viewModel = active(viewModel())
            store.setCalibration(CalibrationRunState.Finished(steps = 0, elapsedMs = 3_000L))

            assertEquals(CalibrationError.NoSteps, viewModel.uiState.value.error)
            assertTrue(
                viewModel.uiState.value.rounds
                    .isEmpty(),
            )
        }

    @Test
    fun `an implausible result shows the out-of-range error`() =
        runTest {
            val viewModel = active(viewModel())
            viewModel.onDistanceChange("10")
            store.setCalibration(CalibrationRunState.Finished(steps = 1_000, elapsedMs = 600_000L))

            val error = viewModel.uiState.value.error
            assertTrue(error is CalibrationError.OutOfRange)
            assertEquals(1f, (error as CalibrationError.OutOfRange).stepLengthCm, 0.001f)
        }

    @Test
    fun `a failed count is surfaced as an error`() =
        runTest {
            val viewModel = active(viewModel())
            store.setCalibration(CalibrationRunState.Failed(TrackingFailure.NO_SENSOR))

            assertEquals(CalibrationError.Failed(TrackingFailure.NO_SENSOR), viewModel.uiState.value.error)
            assertEquals(1, controller.calibrationAcknowledges)
        }

    @Test
    fun `two rounds produce a summary and save the median step length`() =
        runTest {
            val viewModel = active(viewModel())
            store.setCalibration(CalibrationRunState.Finished(steps = 125, elapsedMs = 50_000L))
            store.setCalibration(CalibrationRunState.Finished(steps = 133, elapsedMs = 50_000L))

            val summary = viewModel.uiState.value.summary
            assertNotNull(summary)
            assertEquals(2, summary?.rounds)
            assertEquals((80f + 75.18797f) / 2f, summary?.stepLengthCm ?: 0f, 0.01f)

            viewModel.saveCalibration()

            assertEquals(listOf(summary?.stepLengthCm), settings.stepLengthChanges)
            assertTrue(viewModel.uiState.value.saved)
            assertFalse(viewModel.uiState.value.isDefault)
        }

    @Test
    fun `a single round cannot be saved yet`() =
        runTest {
            val viewModel = active(viewModel())
            store.setCalibration(CalibrationRunState.Finished(steps = 133, elapsedMs = 50_000L))

            viewModel.saveCalibration()

            assertEquals(null, viewModel.uiState.value.summary)
            assertTrue(settings.stepLengthChanges.isEmpty())
        }

    @Test
    fun `reset returns the step length to the default and clears rounds`() =
        runTest {
            settings.setStepLength(82f)
            val viewModel = active(viewModel())
            store.setCalibration(CalibrationRunState.Finished(steps = 133, elapsedMs = 50_000L))

            viewModel.resetCalibration()

            assertEquals(StepLength.Default.centimeters, settings.stepLengthChanges.last(), 0.01f)
            val state = viewModel.uiState.value
            assertTrue(state.rounds.isEmpty())
            assertTrue(state.isDefault)
            assertTrue(state.resetDone)
        }

    @Test
    fun `a failed save is surfaced`() =
        runTest {
            settings.failStepLength = true
            val viewModel = active(viewModel())
            store.setCalibration(CalibrationRunState.Finished(steps = 125, elapsedMs = 50_000L))
            store.setCalibration(CalibrationRunState.Finished(steps = 133, elapsedMs = 50_000L))

            viewModel.saveCalibration()

            assertEquals(CalibrationError.SaveFailed, viewModel.uiState.value.error)
            assertFalse(viewModel.uiState.value.saved)
        }

    @Test
    fun `a running calibration receives live steps and can be stopped`() =
        runTest {
            val viewModel = active(viewModel())
            store.setCalibration(CalibrationRunState.Running(steps = 42, elapsedMs = 30_000L))

            val state = viewModel.uiState.value
            assertTrue(state.running)
            assertEquals(42, state.runSteps)
            assertEquals(30_000L, state.runElapsedMs)

            viewModel.finishRound()
            assertEquals(1, controller.calibrationStops)
        }

    @Test
    fun `distance input accepts commas and keeps settings untouched`() =
        runTest {
            val viewModel = active(viewModel())
            viewModel.onDistanceChange("12,5")

            assertEquals("12.5", viewModel.uiState.value.distanceInput)
            assertFalse(viewModel.uiState.value.distanceInvalid)
        }
}
