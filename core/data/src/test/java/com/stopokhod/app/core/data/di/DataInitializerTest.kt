package com.stopokhod.app.core.data.di

import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
            val settings = FakeInitSettings()
            val initializer =
                DataInitializer(
                    stepRepository = steps,
                    settingsRepository = settings,
                    scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler)),
                )

            initializer.initialize()

            assertEquals(1, steps.initialized)
            assertEquals(1, settings.initialized)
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

        override fun resetToday() = Unit

        override suspend fun deleteAll(): Result<Unit> = Result.success(Unit)
    }

    private class FakeInitSettings : SettingsRepository {
        private val flow = MutableStateFlow(UserSettings())
        override val settings: StateFlow<UserSettings> = flow
        override val goal: StateFlow<Goal> = MutableStateFlow(UserSettings().goal)
        override val weight: StateFlow<Weight> = MutableStateFlow(UserSettings().weight)
        override val stepLength: StateFlow<StepLength> = MutableStateFlow(UserSettings().stepLength)
        override val sensitivity: StateFlow<Sensitivity> = MutableStateFlow(UserSettings().sensitivity)
        override val appIcon: StateFlow<AppIcon> = MutableStateFlow(AppIcon.DEFAULT)
        override val trackingPaused: StateFlow<Boolean> = MutableStateFlow(false)
        override val crashReportsOptOut: StateFlow<Boolean> = MutableStateFlow(false)
        override val analyticsOptIn: StateFlow<Boolean> = MutableStateFlow(false)
        var initialized = 0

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

        override suspend fun setAppIcon(icon: AppIcon) = Result.success(Unit)

        override suspend fun setAppLanguage(language: com.stopokhod.app.core.model.AppLanguage): Result<Unit> =
            Result.success(Unit)

        override suspend fun resetToDefaults(): Result<Unit> = Result.success(Unit)
    }
}
