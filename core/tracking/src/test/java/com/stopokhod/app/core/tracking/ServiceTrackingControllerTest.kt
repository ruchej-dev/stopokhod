package com.stopokhod.app.core.tracking

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.data.diagnostics.AnalyticsEvent
import com.stopokhod.app.core.data.diagnostics.AnalyticsTracker
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.data.tracking.TrackingStateStore
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.TrackingState
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Automatic and explicit start/stop decisions of the tracking controller (docs/REFACTOR_PLAN.md R3.4). */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
)
class ServiceTrackingControllerTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val context: Context = application
    private val settings = FakeControllerSettings()
    private val stateStore = TrackingStateStore()
    private val analytics = FakeAnalytics()
    private val controller = ServiceTrackingController(context, settings, stateStore, analytics)

    @Before
    fun setUp() {
        shadowOf(application).denyPermissions(Manifest.permission.ACTIVITY_RECOGNITION)
    }

    @Test
    fun `automatic start respects the user's pause`() =
        runTest {
            settings.paused = true
            grantPermission()

            controller.startIfAllowed()

            assertEquals(TrackingState.Stopped, stateStore.state.value)
            assertEquals(null, shadowOf(application).nextStartedService)
        }

    @Test
    fun `automatic start asks for permission when it is missing`() =
        runTest {
            controller.startIfAllowed()

            assertEquals(TrackingState.PermissionRequired, stateStore.state.value)
            assertEquals(null, shadowOf(application).nextStartedService)
        }

    @Test
    fun `automatic start launches the service when allowed`() =
        runTest {
            grantPermission()

            controller.startIfAllowed()

            val intent = shadowOf(application).nextStartedService
            assertNotNull(intent)
            assertEquals(StepCounterService::class.java.name, intent.component?.className)
        }

    @Test
    fun `explicit start clears the pause flag and needs permission`() =
        runTest {
            settings.paused = true

            controller.start()

            assertFalse(settings.current().trackingPaused)
            assertEquals(TrackingState.PermissionRequired, stateStore.state.value)
            assertEquals(null, shadowOf(application).nextStartedService)
            assertEquals(emptyList<AnalyticsEvent>(), analytics.events)
        }

    @Test
    fun `explicit start launches the service with permission`() =
        runTest {
            grantPermission()

            controller.start()

            assertEquals(TrackingState.Idle, stateStore.state.value)
            assertFalse(settings.current().trackingPaused)
            assertNotNull(shadowOf(application).nextStartedService)
            assertEquals(listOf(AnalyticsEvent.TRACKING_STARTED), analytics.events)
        }

    @Test
    fun `explicit stop persists the pause and marks tracking stopped`() =
        runTest {
            controller.stop()

            assertTrue(settings.current().trackingPaused)
            assertEquals(TrackingState.Stopped, stateStore.state.value)
            assertEquals(listOf(AnalyticsEvent.TRACKING_STOPPED), analytics.events)
        }

    private fun grantPermission() {
        shadowOf(application).grantPermissions(Manifest.permission.ACTIVITY_RECOGNITION)
    }

    private class FakeAnalytics : AnalyticsTracker {
        val events = mutableListOf<AnalyticsEvent>()

        override fun track(event: AnalyticsEvent) {
            events += event
        }
    }

    private class FakeControllerSettings : SettingsRepository {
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
        override val showEmptyDays: StateFlow<Boolean> = MutableStateFlow(false)
        override val healthConnectEnabled: StateFlow<Boolean> = MutableStateFlow(false)
        override val mapProvider: StateFlow<com.stopokhod.app.core.model.MapProvider> =
            MutableStateFlow(com.stopokhod.app.core.model.MapProvider.OPEN_STREET_MAP)
        override val routeDetail: StateFlow<com.stopokhod.app.core.model.RouteDetail> =
            MutableStateFlow(com.stopokhod.app.core.model.RouteDetail.NORMAL)
        var paused: Boolean
            get() = flow.value.trackingPaused
            set(value) {
                flow.value = flow.value.copy(trackingPaused = value)
            }

        override val cartoApiKey: StateFlow<String> = MutableStateFlow("")
        override val googleApiKey: StateFlow<String> = MutableStateFlow("")

        override suspend fun initialize() = Unit

        override suspend fun current(): UserSettings = flow.value

        override suspend fun setGoal(steps: Int) = Result.success(Unit)

        override suspend fun setWeight(kilograms: Float) = Result.success(Unit)

        override suspend fun setStepLength(centimeters: Float) = Result.success(Unit)

        override suspend fun setSensitivity(points: Int) = Result.success(Unit)

        override suspend fun setTrackingPaused(paused: Boolean): Result<Unit> {
            this.paused = paused
            return Result.success(Unit)
        }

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
