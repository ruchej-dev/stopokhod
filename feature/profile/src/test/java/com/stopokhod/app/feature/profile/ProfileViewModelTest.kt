package com.stopokhod.app.feature.profile

import app.cash.turbine.test
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.AppLanguage
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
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

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {
    private val settings = FakeProfileSettings()
    private val viewModel by lazy { ProfileViewModel(settings) }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `the profile shows stored settings`() =
        runTest {
            settings.settingsFlow.value =
                UserSettings(
                    goal = Goal.of(12_000),
                    weight = Weight.of(80f),
                    stepLength = StepLength.of(70f),
                    sensitivity = Sensitivity.of(40),
                )

            viewModel.uiState.test {
                val state = awaitItem()
                assertEquals(12_000, state.goal.steps)
                assertEquals(80f, state.weight.kilograms)
                assertEquals(70f, state.stepLength.centimeters)
                assertEquals(40, state.sensitivity.value)
                assertFalse(state.saveFailed)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `each slider event is saved through the repository`() =
        runTest {
            viewModel.setGoal(15_000)
            viewModel.setWeight(82f)
            viewModel.setStepLength(70f)
            viewModel.setSensitivity(60)

            val stored = settings.current()
            assertEquals(15_000, stored.goal.steps)
            assertEquals(82f, stored.weight.kilograms)
            assertEquals(70f, stored.stepLength.centimeters)
            assertEquals(60, stored.sensitivity.value)
        }

    @Test
    fun `a failed save is visible in the state and clears after a success`() =
        runTest {
            settings.failNext = true

            viewModel.uiState.test {
                assertFalse(awaitItem().saveFailed)

                viewModel.setGoal(11_000)
                assertTrue(awaitItem().saveFailed)

                viewModel.setGoal(12_000)
                assertFalse(awaitItem().saveFailed)
                cancelAndIgnoreRemainingEvents()
            }
        }

    private class FakeProfileSettings : SettingsRepository {
        val settingsFlow = MutableStateFlow(UserSettings())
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
        var failNext = false

        override val cartoApiKey: StateFlow<String> = MutableStateFlow("")
        override val googleApiKey: StateFlow<String> = MutableStateFlow("")

        override suspend fun initialize() = Unit

        override suspend fun current(): UserSettings = settingsFlow.value

        private fun write(transform: (UserSettings) -> UserSettings): Result<Unit> {
            if (failNext) {
                failNext = false
                return Result.failure(IOException("disk full"))
            }
            settingsFlow.value = transform(settingsFlow.value)
            return Result.success(Unit)
        }

        override suspend fun setGoal(steps: Int) = write { it.copy(goal = Goal.of(steps)) }

        override suspend fun setWeight(kilograms: Float) = write { it.copy(weight = Weight.of(kilograms)) }

        override suspend fun setStepLength(centimeters: Float) =
            write { it.copy(stepLength = StepLength.of(centimeters)) }

        override suspend fun setSensitivity(points: Int) = write { it.copy(sensitivity = Sensitivity.of(points)) }

        override suspend fun setTrackingPaused(paused: Boolean) = write { it.copy(trackingPaused = paused) }

        override suspend fun setCrashReportsOptOut(optOut: Boolean) = write { it.copy(crashReportsOptOut = optOut) }

        override suspend fun setAnalyticsOptIn(optIn: Boolean) = write { it.copy(analyticsOptIn = optIn) }

        override suspend fun setMapProvider(provider: com.stopokhod.app.core.model.MapProvider): Result<Unit> =
            Result.success(Unit)

        override suspend fun setRouteDetail(detail: com.stopokhod.app.core.model.RouteDetail): Result<Unit> =
            Result.success(Unit)

        override suspend fun setAppIcon(icon: AppIcon) = write { it.copy(appIcon = icon) }

        override suspend fun setAppLanguage(language: AppLanguage) = write { it.copy(appLanguage = language) }

        override suspend fun setCartoApiKey(key: String): Result<Unit> = Result.success(Unit)

        override suspend fun setGoogleApiKey(key: String): Result<Unit> = Result.success(Unit)

        override suspend fun setHealthConnectEnabled(enabled: Boolean): Result<Unit> = Result.success(Unit)

        override suspend fun setShowEmptyDays(show: Boolean): Result<Unit> = Result.success(Unit)

        override suspend fun setOnboardingCompleted(completed: Boolean): Result<Unit> = Result.success(Unit)

        override suspend fun resetToDefaults(): Result<Unit> = write { UserSettings() }
    }
}
