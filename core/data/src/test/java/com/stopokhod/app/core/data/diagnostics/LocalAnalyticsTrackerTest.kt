package com.stopokhod.app.core.data.diagnostics

import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalAnalyticsTrackerTest {
    private val settings = FakeAnalyticsSettings()
    private val tracker = LocalAnalyticsTracker(settings)

    @Test
    fun `events are ignored until the user opts in`() {
        tracker.track(AnalyticsEvent.APP_OPENED)

        assertNull(tracker.lastEvent.value)
    }

    @Test
    fun `events are recorded only after the opt-in`() {
        settings.update { it.copy(analyticsOptIn = true) }

        tracker.track(AnalyticsEvent.REPORT_OPENED)

        assertEquals(AnalyticsEvent.REPORT_OPENED, tracker.lastEvent.value)
    }

    private class FakeAnalyticsSettings : SettingsRepository {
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

        fun update(transform: (UserSettings) -> UserSettings) {
            flow.value = transform(flow.value)
        }

        override val cartoApiKey: StateFlow<String> = MutableStateFlow("")
        override val googleApiKey: StateFlow<String> = MutableStateFlow("")

        override suspend fun initialize() = Unit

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
