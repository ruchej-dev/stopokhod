package com.stopokhod.app.ui.onboarding

import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.AppLanguage
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.MapProvider
import com.stopokhod.app.core.model.RouteDetail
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

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {
    private val settings = FakeOnboardingSettings()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a fresh install shows the onboarding`() =
        runTest {
            val viewModel = OnboardingViewModel(settings)

            assertEquals(OnboardingState.Visible, viewModel.state.value)
        }

    @Test
    fun `a completed onboarding stays hidden`() =
        runTest {
            settings.settingsFlow.value = UserSettings(onboardingCompleted = true)

            val viewModel = OnboardingViewModel(settings)

            assertEquals(OnboardingState.Hidden, viewModel.state.value)
        }

    @Test
    fun `finishing hides the onboarding and persists the flag once`() =
        runTest {
            val viewModel = OnboardingViewModel(settings)

            viewModel.finish()
            viewModel.finish()

            assertEquals(OnboardingState.Hidden, viewModel.state.value)
            assertTrue(settings.savedFlag)
            assertEquals(1, settings.writes)
        }

    private class FakeOnboardingSettings : SettingsRepository {
        val settingsFlow = MutableStateFlow(UserSettings())
        var savedFlag = false
        var writes = 0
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
        override val mapProvider: StateFlow<MapProvider> = MutableStateFlow(MapProvider.OPEN_STREET_MAP)
        override val routeDetail: StateFlow<RouteDetail> = MutableStateFlow(RouteDetail.NORMAL)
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

        override suspend fun setMapProvider(provider: MapProvider) = Result.success(Unit)

        override suspend fun setRouteDetail(detail: RouteDetail) = Result.success(Unit)

        override suspend fun setCartoApiKey(key: String) = Result.success(Unit)

        override suspend fun setGoogleApiKey(key: String) = Result.success(Unit)

        override suspend fun setHealthConnectEnabled(enabled: Boolean): Result<Unit> = Result.success(Unit)

        override suspend fun setShowEmptyDays(show: Boolean): Result<Unit> = Result.success(Unit)

        override suspend fun setOnboardingCompleted(completed: Boolean): Result<Unit> {
            writes++
            savedFlag = completed
            assertFalse(settingsFlow.value.onboardingCompleted && completed)
            settingsFlow.value = settingsFlow.value.copy(onboardingCompleted = completed)
            return Result.success(Unit)
        }

        override suspend fun setAppIcon(icon: AppIcon) = Result.success(Unit)

        override suspend fun setAppLanguage(language: AppLanguage) = Result.success(Unit)

        override suspend fun resetToDefaults() = Result.success(Unit)
    }
}
