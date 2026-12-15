package com.stopokhod.app.feature.info

import app.cash.turbine.test
import com.stopokhod.app.core.data.debug.StepDebugRepository
import com.stopokhod.app.core.data.tracking.TrackingStateStore
import com.stopokhod.app.core.model.StepDebugEvent
import com.stopokhod.app.core.model.StepDebugState
import com.stopokhod.app.core.model.TrackingState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
import java.io.IOException

/** State and actions of the secret step-debug screen. */
@OptIn(ExperimentalCoroutinesApi::class)
class DebugViewModelTest {
    private val debug = FakeStepDebugRepository()
    private val trackingState = TrackingStateStore()
    private val viewModel by lazy { DebugViewModel(debug, trackingState) }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `the state mirrors the debug recorder and tracking state`() =
        runTest {
            debug.stateFlow.value =
                StepDebugState(
                    enabled = true,
                    loaded = true,
                    startedAtMs = 1_000L,
                    eventsCount = 2,
                    stepsAdded = 65,
                    stationarySteps = 60,
                    rawStart = 100f,
                    rawLast = 165f,
                )
            trackingState.set(TrackingState.Running(com.stopokhod.app.core.model.StepSourceType.STEP_COUNTER))

            viewModel.uiState.test {
                val state = awaitItem()
                assertTrue(state.enabled)
                assertEquals(65, state.stepsAdded)
                assertEquals(60, state.stationarySteps)
                assertEquals(
                    TrackingState.Running(com.stopokhod.app.core.model.StepSourceType.STEP_COUNTER),
                    state.tracking,
                )
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `enabling and disabling debug mode reach the repository`() =
        runTest {
            viewModel.uiState.test {
                awaitItem()

                viewModel.setEnabled(true)
                assertTrue(debug.stateFlow.value.enabled)
                awaitItem()

                viewModel.setEnabled(false)
                assertFalse(debug.stateFlow.value.enabled)
                awaitItem()

                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a failed switch change is visible`() =
        runTest {
            debug.failEnable = true

            viewModel.uiState.test {
                awaitItem()

                viewModel.setEnabled(true)
                assertTrue(awaitItem().action.saveFailed)

                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a successful export reports the exported event count`() =
        runTest {
            debug.exportCount = 7

            viewModel.uiState.test {
                awaitItem()

                viewModel.exportCsv("content://test/debug.csv")
                assertEquals(7, awaitItem().action.exportedEvents)

                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a failed export is visible`() =
        runTest {
            debug.failExport = true

            viewModel.uiState.test {
                awaitItem()

                viewModel.exportCsv("content://test/debug.csv")
                assertTrue(awaitItem().action.exportFailed)

                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `clearing the report removes the recent events`() =
        runTest {
            debug.events = listOf(SAMPLE_EVENT)
            debug.stateFlow.value = StepDebugState(enabled = true, loaded = true, eventsCount = 1)

            viewModel.uiState.test {
                val initial = awaitItem()
                assertEquals(1, initial.events.size)

                viewModel.clearReport()
                val afterClear = awaitItem()
                assertEquals(1, debug.clears)
                assertEquals(emptyList<StepDebugEvent>(), afterClear.events)

                cancelAndIgnoreRemainingEvents()
            }
        }

    private class FakeStepDebugRepository : StepDebugRepository {
        val stateFlow = MutableStateFlow(StepDebugState(loaded = true))
        override val state: StateFlow<StepDebugState> = stateFlow
        var events: List<StepDebugEvent> = emptyList()
        var failEnable = false
        var failExport = false
        var exportCount = 0
        var clears = 0

        override fun initialize() = Unit

        override fun recordRawCounter(
            raw: Float,
            todaySteps: Int,
        ) = Unit

        override fun recordStepDelta(
            delta: Int,
            todaySteps: Int,
        ) = Unit

        override fun recordMotion(deviationMps2: Float) = Unit

        override suspend fun setEnabled(enabled: Boolean): Result<Unit> {
            if (failEnable) return Result.failure(IOException("disk full"))
            stateFlow.value = stateFlow.value.copy(enabled = enabled)
            return Result.success(Unit)
        }

        override suspend fun clear(): Result<Unit> {
            clears++
            events = emptyList()
            stateFlow.value = stateFlow.value.copy(eventsCount = 0)
            return Result.success(Unit)
        }

        override suspend fun recentEvents(limit: Int): List<StepDebugEvent> = events.takeLast(limit)

        override fun suggestedExportFileName(): String = "stopokhod-step-debug.csv"

        override suspend fun exportCsv(documentUri: String): Result<Int> =
            if (failExport) {
                Result.failure(IOException("no space"))
            } else {
                Result.success(exportCount)
            }
    }

    private companion object {
        val SAMPLE_EVENT =
            StepDebugEvent(
                timestampMs = 1_000L,
                kind = com.stopokhod.app.core.model.StepDebugEventKind.RAW_COUNTER,
                raw = 100f,
                delta = 5,
                todaySteps = 5,
                motion = 0.04f,
            )
    }
}
