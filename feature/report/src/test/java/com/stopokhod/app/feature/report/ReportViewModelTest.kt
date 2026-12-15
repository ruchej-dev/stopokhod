package com.stopokhod.app.feature.report

import app.cash.turbine.test
import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.WorkoutRepository
import com.stopokhod.app.core.data.diagnostics.AnalyticsEvent
import com.stopokhod.app.core.data.diagnostics.AnalyticsTracker
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import com.stopokhod.app.core.model.WorkoutSession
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class ReportViewModelTest {
    private val today = LocalDate.of(2024, 5, 15)
    private val steps = FakeReportSteps(today)
    private val settings = FakeReportSettings()
    private val workouts = FakeReportWorkouts()
    private val analytics = FakeReportAnalytics()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `the report is built from persisted history and today's live row`() =
        runTest {
            steps.historyFlow.value =
                listOf(
                    StepDay(today.minusDays(1), 4_000),
                    StepDay(today.minusDays(2), 1_000),
                )
            steps.todayFlow.value = StepDay(today, 2_000)

            ReportViewModel(steps, settings, workouts, analytics).uiState.test {
                val state = awaitItem()
                assertEquals(7_000, state.weekTotal)
                assertEquals(7, state.week.size)
                assertEquals(today.minusDays(1), state.bestDay?.date)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a new goal rebuilds the bar scale`() =
        runTest {
            steps.todayFlow.value = StepDay(today, 5_000)
            val viewModel = ReportViewModel(steps, settings, workouts, analytics)

            viewModel.uiState.test {
                assertEquals(0.5f, awaitItem().week.single { it.isToday }.fraction, TOLERANCE)

                settings.goalFlow.value = Goal.of(20_000)
                assertEquals(0.25f, awaitItem().week.single { it.isToday }.fraction, TOLERANCE)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a new weight rebuilds top day calories`() =
        runTest {
            steps.todayFlow.value = StepDay(today, 10_000)
            val viewModel = ReportViewModel(steps, settings, workouts, analytics)

            viewModel.uiState.test {
                assertEquals(263, awaitItem().topDays.first().caloriesKcal)

                settings.weightFlow.value = Weight.of(80f)
                assertEquals(300, awaitItem().topDays.first().caloriesKcal)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `an empty history has no best day`() =
        runTest {
            ReportViewModel(steps, settings, workouts, analytics).uiState.test {
                val state = awaitItem()
                assertEquals(0, state.weekTotal)
                assertNull(state.bestDay)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `selecting a day shows its details and clearing hides them`() =
        runTest {
            steps.historyFlow.value = listOf(StepDay(today.minusDays(1), 10_000))
            steps.todayFlow.value = StepDay(today, 2_000)
            val viewModel = ReportViewModel(steps, settings, workouts, analytics)

            viewModel.uiState.test {
                assertNull(awaitItem().selectedDay)

                viewModel.selectDay(today.minusDays(1))
                val detail = awaitItem().selectedDay
                assertEquals(today.minusDays(1), detail?.date)
                assertEquals(10_000, detail?.steps)
                assertEquals(100, detail?.percent)
                assertEquals(263, detail?.caloriesKcal)

                viewModel.clearSelection()
                assertNull(awaitItem().selectedDay)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `selected day details follow the live today row and new settings`() =
        runTest {
            steps.todayFlow.value = StepDay(today, 5_000)
            val viewModel = ReportViewModel(steps, settings, workouts, analytics)

            viewModel.uiState.test {
                awaitItem()
                viewModel.selectDay(today)
                assertEquals(50, awaitItem().selectedDay?.percent)

                steps.todayFlow.value = StepDay(today, 8_000)
                assertEquals(80, awaitItem().selectedDay?.percent)

                settings.goalFlow.value = Goal.of(20_000)
                assertEquals(40, awaitItem().selectedDay?.percent)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `saved workouts feed the average speed in steps per minute`() =
        runTest {
            workouts.sessionsFlow.value =
                listOf(
                    workoutSession(steps = 600, durationMs = 300_000L),
                    workoutSession(steps = 300, durationMs = 180_000L),
                )

            ReportViewModel(steps, settings, workouts, analytics).uiState.test {
                assertEquals(112, awaitItem().averageCadenceSpm)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `deleting workout history clears the average speed`() =
        runTest {
            workouts.sessionsFlow.value = listOf(workoutSession(steps = 600, durationMs = 300_000L))
            val viewModel = ReportViewModel(steps, settings, workouts, analytics)

            viewModel.uiState.test {
                assertEquals(120, awaitItem().averageCadenceSpm)
                workouts.sessionsFlow.value = emptyList()
                assertNull(awaitItem().averageCadenceSpm)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `editing the selected day reaches the step repository`() =
        runTest {
            val viewModel = ReportViewModel(steps, settings, workouts, analytics)

            viewModel.uiState.test {
                awaitItem()
                viewModel.selectDay(today.minusDays(1))
                awaitItem()

                viewModel.setSelectedDaySteps(4_200)
                assertEquals(false, viewModel.uiState.value.selectedDaySaveFailed)
                assertEquals(listOf(today.minusDays(1) to 4_200), steps.editedDays)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a failed day edit is visible in the sheet state until the sheet closes`() =
        runTest {
            steps.failEdit = true
            val viewModel = ReportViewModel(steps, settings, workouts, analytics)

            viewModel.uiState.test {
                awaitItem()
                viewModel.selectDay(today)
                awaitItem()

                viewModel.setSelectedDaySteps(4_200)
                assertEquals(true, awaitItem().selectedDaySaveFailed)

                viewModel.clearSelection()
                val closed = awaitItem()
                assertEquals(false, closed.selectedDaySaveFailed)
                assertNull(closed.selectedDay)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `zero-step days are hidden by default and shown when enabled`() =
        runTest {
            steps.historyFlow.value =
                listOf(
                    StepDay(today.minusDays(1), 4_000),
                    StepDay(today.minusDays(2), 0),
                )
            steps.todayFlow.value = StepDay(today, 2_000)
            val viewModel = ReportViewModel(steps, settings, workouts, analytics)

            viewModel.uiState.test {
                val hidden = awaitItem().visibleMonth
                assertEquals(setOf(today, today.minusDays(1)), hidden.map { it.date }.toSet())
                assertEquals(false, viewModel.uiState.value.showEmptyDays)

                viewModel.setShowEmptyDays(true)
                val shown = awaitItem()
                assertEquals(true, shown.showEmptyDays)
                assertEquals(30, shown.visibleMonth.size)
                assertEquals(true, settings.showEmptyDaysFlow.value)

                viewModel.setShowEmptyDays(false)
                assertEquals(2, awaitItem().visibleMonth.size)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `opening the report emits the analytics event`() =
        runTest {
            ReportViewModel(steps, settings, workouts, analytics)

            assertEquals(listOf(AnalyticsEvent.REPORT_OPENED), analytics.events)
        }

    private fun workoutSession(
        steps: Int,
        durationMs: Long,
    ) = WorkoutSession(
        startedAtEpochMs = 1_000L,
        endedAtEpochMs = 1_000L + durationMs,
        activeDurationMs = durationMs,
        steps = steps,
        distanceMeters = 400f,
        averageSpeedKmh = 5f,
        maxSpeedKmh = 6f,
        stepLengthCm = 75f,
        source = null,
    )

    private class FakeReportWorkouts : WorkoutRepository {
        val sessionsFlow = MutableStateFlow<List<WorkoutSession>>(emptyList())
        override val sessions: StateFlow<List<WorkoutSession>> = sessionsFlow

        override suspend fun save(session: WorkoutSession): Result<Long> = Result.success(1L)

        override suspend fun delete(id: Long): Result<Unit> = Result.success(Unit)

        override suspend fun deleteAll(): Result<Unit> = Result.success(Unit)
    }

    private class FakeReportAnalytics : AnalyticsTracker {
        val events = mutableListOf<AnalyticsEvent>()

        override fun track(event: AnalyticsEvent) {
            events += event
        }
    }

    private class FakeReportSteps(
        private val date: LocalDate,
    ) : StepRepository {
        val todayFlow = MutableStateFlow(StepDay(date, 0))
        val historyFlow = MutableStateFlow<List<StepDay>>(emptyList())
        override val today: StateFlow<StepDay> = todayFlow
        override val history: StateFlow<List<StepDay>> = historyFlow

        override fun initialize() = Unit

        override fun syncDay() = Unit

        override fun onRawCounter(
            raw: Float,
            sensitivity: Sensitivity,
        ): Int = todayFlow.value.steps

        override fun addSteps(
            delta: Int,
            sensitivity: Sensitivity,
        ): Int = todayFlow.value.steps

        override fun setTodaySteps(steps: Int) = Unit

        val editedDays = mutableListOf<Pair<LocalDate, Int>>()
        var failEdit = false

        override suspend fun setDaySteps(
            date: LocalDate,
            steps: Int,
        ): Result<Unit> {
            if (failEdit) return Result.failure(IllegalStateException("disk full"))
            editedDays += date to steps
            return Result.success(Unit)
        }

        override suspend fun importDays(days: List<com.stopokhod.app.core.model.StepDay>): Result<Int> =
            Result.success(days.size)

        override suspend fun deleteAll(): Result<Unit> = Result.success(Unit)
    }

    private class FakeReportSettings : SettingsRepository {
        private val settingsFlow = MutableStateFlow(UserSettings())
        val goalFlow = MutableStateFlow(Goal.of(10_000))
        override val settings: StateFlow<UserSettings> = settingsFlow
        override val goal: StateFlow<Goal> = goalFlow
        val weightFlow = MutableStateFlow(Weight.of(70f))
        val stepLengthFlow = MutableStateFlow(StepLength.of(75f))
        override val weight: StateFlow<Weight> = weightFlow
        override val stepLength: StateFlow<StepLength> = stepLengthFlow
        override val sensitivity: StateFlow<Sensitivity> = MutableStateFlow(UserSettings().sensitivity)
        override val appIcon: StateFlow<AppIcon> = MutableStateFlow(AppIcon.DEFAULT)
        override val trackingPaused: StateFlow<Boolean> = MutableStateFlow(false)
        override val crashReportsOptOut: StateFlow<Boolean> = MutableStateFlow(false)
        override val analyticsOptIn: StateFlow<Boolean> = MutableStateFlow(false)
        val showEmptyDaysFlow = MutableStateFlow(false)
        override val showEmptyDays: StateFlow<Boolean> = showEmptyDaysFlow
        override val healthConnectEnabled: StateFlow<Boolean> = MutableStateFlow(false)
        override val mapProvider: StateFlow<com.stopokhod.app.core.model.MapProvider> =
            MutableStateFlow(com.stopokhod.app.core.model.MapProvider.OPEN_STREET_MAP)
        override val routeDetail: StateFlow<com.stopokhod.app.core.model.RouteDetail> =
            MutableStateFlow(com.stopokhod.app.core.model.RouteDetail.NORMAL)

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

        override suspend fun setShowEmptyDays(show: Boolean): Result<Unit> {
            showEmptyDaysFlow.value = show
            return Result.success(Unit)
        }

        override suspend fun setOnboardingCompleted(completed: Boolean): Result<Unit> = Result.success(Unit)

        override suspend fun resetToDefaults(): Result<Unit> = Result.success(Unit)
    }

    private companion object {
        const val TOLERANCE = 0.0001f
    }
}
