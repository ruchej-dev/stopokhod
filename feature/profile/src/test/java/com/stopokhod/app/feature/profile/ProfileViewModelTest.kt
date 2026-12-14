package com.stopokhod.app.feature.profile

import app.cash.turbine.test
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.data.tracking.TrackingStateStore
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.TrackingState
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import com.stopokhod.app.core.sensor.DeviceCapabilities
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
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {
    private val settings = FakeProfileSettings()
    private val stateStore = TrackingStateStore()
    private val capabilities =
        DeviceCapabilities(
            hasStepCounter = true,
            hasStepDetector = false,
            hasAccelerometer = true,
            hasSignificantMotion = false,
            hasGyroscope = true,
            hasHeartRate = false,
            stepSensorName = "Fake counter",
            stepSensorVendor = "Fake vendor",
        )

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `the profile shows stored settings tracking state and capabilities`() =
        runTest {
            settings.settingsFlow.value =
                UserSettings(
                    goal = Goal.of(12_000),
                    weight = Weight.of(80f),
                    stepLength = StepLength.of(70f),
                    sensitivity = Sensitivity.of(40),
                )
            stateStore.set(TrackingState.Running(StepSourceType.STEP_COUNTER))

            ProfileViewModel(settings, stateStore, capabilities).uiState.test {
                val state = awaitItem()
                assertEquals(12_000, state.goal.steps)
                assertEquals(80f, state.weight.kilograms)
                assertEquals(70f, state.stepLength.centimeters)
                assertEquals(40, state.sensitivity.value)
                assertEquals(TrackingState.Running(StepSourceType.STEP_COUNTER), state.tracking)
                assertEquals(capabilities, state.capabilities)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `tracking state changes are reflected immediately`() =
        runTest {
            val viewModel = ProfileViewModel(settings, stateStore, capabilities)
            viewModel.uiState.test {
                assertEquals(TrackingState.Idle, awaitItem().tracking)

                stateStore.set(TrackingState.Stopped)
                assertEquals(TrackingState.Stopped, awaitItem().tracking)

                stateStore.set(TrackingState.NoSensor)
                assertEquals(TrackingState.NoSensor, awaitItem().tracking)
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

        override suspend fun initialize() = Unit

        override suspend fun current(): UserSettings = settingsFlow.value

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
