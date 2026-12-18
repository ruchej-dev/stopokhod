package com.stopokhod.app.feature.today

import app.cash.turbine.test
import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.debug.StepDebugRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.data.tracking.TrackingController
import com.stopokhod.app.core.data.tracking.TrackingStateStore
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepDebugEvent
import com.stopokhod.app.core.model.StepDebugState
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.TrackingFailure
import com.stopokhod.app.core.model.TrackingState
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModelTest {
    private val today = LocalDate.of(2024, 5, 15)
    private val steps = FakeTodaySteps(today)
    private val settings = FakeTodaySettings()
    private val stateStore = TrackingStateStore()
    private val tracking = FakeTodayTrackingController()
    private val debug = FakeTodayDebug()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() =
        TodayViewModel(
            steps,
            settings,
            stateStore,
            tracking,
            debug,
            DebugStepControls { delta -> steps.addSteps(delta, settings.sensitivity.value) },
        )

    @Test
    fun `the state combines steps settings and tracking`() =
        runTest {
            steps.todayFlow.value = StepDay(today, 2_500)
            settings.change(UserSettings(goal = Goal.of(10_000)))
            stateStore.set(TrackingState.Running(StepSourceType.STEP_COUNTER))

            viewModel().uiState.test {
                val state = awaitItem()
                assertEquals(2_500, state.steps)
                assertEquals(25, state.percent)
                assertEquals(TrackingState.Running(StepSourceType.STEP_COUNTER), state.tracking)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `changes flow into the state without a restart`() =
        runTest {
            val viewModel = viewModel()
            viewModel.uiState.test {
                assertEquals(0, awaitItem().steps)

                steps.todayFlow.value = StepDay(today, 1_000)
                assertEquals(1_000, awaitItem().steps)

                settings.change(UserSettings(goal = Goal.of(4_000)))
                assertEquals(25, awaitItem().percent)

                stateStore.set(TrackingState.NoSensor)
                assertEquals(TrackingState.NoSensor, awaitItem().tracking)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `start and stop events reach the tracking controller`() =
        runTest {
            val viewModel = viewModel()

            viewModel.startTracking()
            viewModel.stopTracking()

            assertEquals(1, tracking.starts)
            assertEquals(1, tracking.stops)
        }

    @Test
    fun `a failed start is exposed as the failed state`() =
        runTest {
            stateStore.set(TrackingState.Failed(TrackingFailure.START_REJECTED))

            viewModel().uiState.test {
                assertEquals(TrackingState.Failed(TrackingFailure.START_REJECTED), awaitItem().tracking)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `demo step injection goes through the repository with the current sensitivity`() =
        runTest {
            val viewModel = viewModel()

            viewModel.addSteps(500)

            assertEquals(listOf(500), steps.addedDeltas)
            assertEquals(Sensitivity.Default, steps.lastSensitivity)
        }

    private class FakeTodayDebug : StepDebugRepository {
        val stateFlow = MutableStateFlow(StepDebugState(loaded = true))
        override val state: StateFlow<StepDebugState> = stateFlow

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
            stateFlow.value = stateFlow.value.copy(enabled = enabled)
            return Result.success(Unit)
        }

        override suspend fun clear(): Result<Unit> = Result.success(Unit)

        override suspend fun recentEvents(limit: Int): List<StepDebugEvent> = emptyList()

        override fun suggestedExportFileName(): String = "stopokhod-step-debug.csv"

        override suspend fun exportCsv(documentUri: String): Result<Int> = Result.success(0)
    }

    private class FakeTodaySteps(
        private val date: LocalDate,
    ) : StepRepository {
        val todayFlow = MutableStateFlow(StepDay(date, 0))
        val historyFlow = MutableStateFlow<List<StepDay>>(emptyList())
        override val today: StateFlow<StepDay> = todayFlow
        override val history: StateFlow<List<StepDay>> = historyFlow
        val addedDeltas = mutableListOf<Int>()
        var lastSensitivity: Sensitivity? = null

        override fun initialize() = Unit

        override fun syncDay() = Unit

        override fun onRawCounter(
            raw: Float,
            sensitivity: Sensitivity,
        ): Int = todayFlow.value.steps

        override fun addSteps(
            delta: Int,
            sensitivity: Sensitivity,
        ): Int {
            addedDeltas += delta
            lastSensitivity = sensitivity
            val updated = todayFlow.value.copy(steps = todayFlow.value.steps + delta)
            todayFlow.value = updated
            return updated.steps
        }

        override fun setTodaySteps(steps: Int) = Unit

        override suspend fun setDaySteps(
            date: java.time.LocalDate,
            steps: Int,
        ): Result<Unit> = Result.success(Unit)

        override suspend fun importDays(days: List<com.stopokhod.app.core.model.StepDay>): Result<Int> =
            Result.success(days.size)

        override suspend fun deleteAll(): Result<Unit> = Result.success(Unit)
    }

    @Test
    fun `debug recording is exposed to the screen`() =
        runTest {
            debug.stateFlow.value = StepDebugState(enabled = true, loaded = true)

            viewModel().uiState.test {
                assertTrue(awaitItem().debugRecording)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `the streak is built from the history and today's live steps`() =
        runTest {
            steps.historyFlow.value =
                listOf(
                    StepDay(today.minusDays(1), 11_000),
                    StepDay(today.minusDays(2), 10_000),
                    StepDay(today.minusDays(3), 5_000),
                )
            steps.todayFlow.value = StepDay(today, 1_000)

            viewModel().uiState.test {
                val state = awaitItem()
                assertEquals(2, state.streakDays)
                assertEquals(false, state.goalReached)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `crossing the daily goal emits a celebration event once per crossing`() =
        runTest {
            val viewModel = viewModel()
            val events = mutableListOf<TodayEvent>()
            val collector =
                launch(UnconfinedTestDispatcher(testScheduler)) {
                    viewModel.events.collect { events += it }
                }

            steps.todayFlow.value = StepDay(today, 10_000)
            assertEquals(listOf(TodayEvent.GoalReached), events)

            steps.todayFlow.value = StepDay(today, 10_500)
            assertEquals(1, events.size)

            steps.todayFlow.value = StepDay(today, 0)
            steps.todayFlow.value = StepDay(today, 10_000)
            assertEquals(2, events.size)
            collector.cancel()
        }

    @Test
    fun `opening the screen with the goal already reached does not celebrate`() =
        runTest {
            steps.todayFlow.value = StepDay(today, 12_000)
            val viewModel = viewModel()
            val events = mutableListOf<TodayEvent>()
            val collector =
                launch(UnconfinedTestDispatcher(testScheduler)) {
                    viewModel.events.collect { events += it }
                }

            steps.todayFlow.value = StepDay(today, 12_100)

            assertTrue(events.isEmpty())
            collector.cancel()
        }

    private class FakeTodaySettings : SettingsRepository {
        private val settingsFlow = MutableStateFlow(UserSettings())
        override val settings: StateFlow<UserSettings> = settingsFlow
        override val goal: StateFlow<Goal> = MutableStateFlow(UserSettings().goal)
        override val weight: StateFlow<Weight> = MutableStateFlow(UserSettings().weight)
        override val stepLength: StateFlow<StepLength> = MutableStateFlow(UserSettings().stepLength)
        override val sensitivity: StateFlow<Sensitivity> = MutableStateFlow(UserSettings().sensitivity)
        override val appIcon: StateFlow<AppIcon> = MutableStateFlow(AppIcon.DEFAULT)
        override val trackingPaused: StateFlow<Boolean> = MutableStateFlow(false)
        override val crashReportsOptOut: StateFlow<Boolean> = MutableStateFlow(false)
        override val analyticsOptIn: StateFlow<Boolean> = MutableStateFlow(false)
        override val showEmptyDays: StateFlow<Boolean> = MutableStateFlow(false)
        override val healthConnectEnabled: StateFlow<Boolean> = MutableStateFlow(false)
        override val mapProvider: StateFlow<com.stopokhod.app.core.model.MapProvider> =
            MutableStateFlow(com.stopokhod.app.core.model.MapProvider.OPEN_STREET_MAP)
        override val routeDetail: StateFlow<com.stopokhod.app.core.model.RouteDetail> =
            MutableStateFlow(com.stopokhod.app.core.model.RouteDetail.NORMAL)

        fun change(updated: UserSettings) {
            settingsFlow.value = updated
        }

        override val cartoApiKey: StateFlow<String> = MutableStateFlow("")
        override val googleApiKey: StateFlow<String> = MutableStateFlow("")

        override suspend fun initialize() = Unit

        override suspend fun current(): UserSettings = settingsFlow.value

        override suspend fun setGoal(steps: Int) = Result.success(Unit)

        override suspend fun setWeight(kilograms: Float) = Result.success(Unit)

        override suspend fun setStepLength(centimeters: Float) = Result.success(Unit)

        override suspend fun setSensitivity(points: Int) = Result.success(Unit)

        override suspend fun setTrackingPaused(paused: Boolean) = Result.success(Unit)

        override suspend fun setCrashReportsOptOut(optOut: Boolean) = Result.success(Unit)

        override suspend fun setAnalyticsOptIn(optIn: Boolean) = Result.success(Unit)

        override suspend fun setMapProvider(provider: com.stopokhod.app.core.model.MapProvider): Result<Unit> =
            Result.success(Unit)

        override suspend fun setRouteDetail(detail: com.stopokhod.app.core.model.RouteDetail): Result<Unit> =
            Result.success(Unit)

        override suspend fun setAppIcon(icon: AppIcon) = Result.success(Unit)

        override suspend fun setAppLanguage(language: com.stopokhod.app.core.model.AppLanguage): Result<Unit> =
            Result.success(Unit)

        override suspend fun setCartoApiKey(key: String): Result<Unit> = Result.success(Unit)

        override suspend fun setGoogleApiKey(key: String): Result<Unit> = Result.success(Unit)

        override suspend fun setHealthConnectEnabled(enabled: Boolean): Result<Unit> = Result.success(Unit)

        override suspend fun setShowEmptyDays(show: Boolean): Result<Unit> = Result.success(Unit)

        override suspend fun setOnboardingCompleted(completed: Boolean): Result<Unit> = Result.success(Unit)

        override suspend fun resetToDefaults(): Result<Unit> = Result.success(Unit)
    }

    private class FakeTodayTrackingController : TrackingController {
        var starts = 0
        var stops = 0

        override suspend fun startIfAllowed() = Unit

        override suspend fun start() {
            starts++
        }

        override suspend fun stop() {
            stops++
        }
    }
}
