package com.stopokhod.app.core.data.di

import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.WorkoutRepository
import com.stopokhod.app.core.data.debug.StepDebugRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepDebugEvent
import com.stopokhod.app.core.model.StepDebugState
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import com.stopokhod.app.core.model.WorkoutSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Process-start initialization runs both storage bootstraps without touching the main thread. */
@OptIn(ExperimentalCoroutinesApi::class)
class DataInitializerTest {
    @Test
    fun `initialize bootstraps steps and settings`() =
        runTest {
            val steps = FakeInitSteps()
            val settings = FakeInitSettings().apply { flow.value = UserSettings(trashRetentionDays = 5) }
            val workouts = FakeInitWorkouts()
            val debug = FakeInitDebug()
            val initializer =
                DataInitializer(
                    stepRepository = steps,
                    settingsRepository = settings,
                    workoutRepository = workouts,
                    stepDebugRepository = debug,
                    scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler)),
                )

            initializer.initialize()

            assertEquals(1, steps.initialized)
            assertEquals(1, settings.initialized)
            assertEquals(1, debug.initialized)
            assertEquals(listOf(5), workouts.purgedWith)
        }

    private class FakeInitWorkouts : WorkoutRepository {
        override val sessions: StateFlow<List<WorkoutSession>> = MutableStateFlow(emptyList())
        val purgedWith = mutableListOf<Int>()

        override suspend fun save(session: WorkoutSession): Result<Long> = Result.success(1L)

        override suspend fun deleteAll(): Result<Unit> = Result.success(Unit)

        override suspend fun purgeExpired(retentionDays: Int): Result<Int> {
            purgedWith += retentionDays
            return Result.success(0)
        }
    }

    private class FakeInitDebug : StepDebugRepository {
        override val state: StateFlow<StepDebugState> = MutableStateFlow(StepDebugState())
        var initialized = 0

        override fun initialize() {
            initialized++
        }

        override fun recordRawCounter(
            raw: Float,
            todaySteps: Int,
        ) = Unit

        override fun recordStepDelta(
            delta: Int,
            todaySteps: Int,
        ) = Unit

        override fun recordMotion(deviationMps2: Float) = Unit

        override suspend fun setEnabled(enabled: Boolean): Result<Unit> = Result.success(Unit)

        override suspend fun clear(): Result<Unit> = Result.success(Unit)

        override suspend fun recentEvents(limit: Int): List<StepDebugEvent> = emptyList()

        override fun suggestedExportFileName(): String = "debug.csv"

        override suspend fun exportCsv(documentUri: String): Result<Int> = Result.success(0)
    }

    private class FakeInitSteps : StepRepository {
        override val today: StateFlow<StepDay> = MutableStateFlow(StepDay(LocalDate.of(2024, 5, 15), 0))
        override val history: StateFlow<List<StepDay>> = MutableStateFlow(emptyList())
        var initialized = 0

        override fun initialize() {
            initialized++
        }

        override fun syncDay() = Unit

        override fun onRawCounter(
            raw: Float,
            sensitivity: Sensitivity,
        ): Int = 0

        override fun addSteps(
            delta: Int,
            sensitivity: Sensitivity,
        ): Int = 0

        override fun setTodaySteps(steps: Int) = Unit

        override suspend fun setDaySteps(
            date: java.time.LocalDate,
            steps: Int,
        ): Result<Unit> = Result.success(Unit)

        override suspend fun importDays(days: List<com.stopokhod.app.core.model.StepDay>): Result<Int> =
            Result.success(days.size)

        override suspend fun deleteAll(): Result<Unit> = Result.success(Unit)
    }

    private class FakeInitSettings : SettingsRepository {
        val flow = MutableStateFlow(UserSettings())
        override val settings: StateFlow<UserSettings> = flow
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
        var initialized = 0

        override val cartoApiKey: StateFlow<String> = MutableStateFlow("")
        override val googleApiKey: StateFlow<String> = MutableStateFlow("")

        override suspend fun initialize() {
            initialized++
        }

        override suspend fun current(): UserSettings = flow.value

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
}
