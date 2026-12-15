package com.stopokhod.app.core.data.settings

import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.AppLanguage
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.MapProvider
import com.stopokhod.app.core.model.RouteDetail
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import kotlinx.coroutines.flow.StateFlow

/**
 * Single owner of user settings: goal, weight, step length, sensitivity and the launcher icon.
 *
 * An interface so that screens and ViewModels can be tested with hand-written fakes; the
 * DataStore Proto implementation is [DataStoreSettingsRepository] (docs/REFACTOR_PLAN.md R4.1).
 */
@Suppress("TooManyFunctions")
interface SettingsRepository {
    /** Current settings; product defaults until the first read from disk completes. */
    val settings: StateFlow<UserSettings>

    val goal: StateFlow<Goal>

    val weight: StateFlow<Weight>

    val stepLength: StateFlow<StepLength>

    val sensitivity: StateFlow<Sensitivity>

    val appIcon: StateFlow<AppIcon>

    val trackingPaused: StateFlow<Boolean>

    val crashReportsOptOut: StateFlow<Boolean>

    val analyticsOptIn: StateFlow<Boolean>

    /** True when the report's 30-day list also shows days with zero steps. */
    val showEmptyDays: StateFlow<Boolean>

    /** True only when the user explicitly enabled Health Connect import/export. */
    val healthConnectEnabled: StateFlow<Boolean>

    val mapProvider: StateFlow<MapProvider>

    val routeDetail: StateFlow<RouteDetail>

    /** User-provided CARTO Basemaps API key; empty when not configured. */
    val cartoApiKey: StateFlow<String>

    /** User-provided Google Maps Platform API key; empty when not configured. */
    val googleApiKey: StateFlow<String>

    /** Imports legacy settings and restores the stored launcher icon; call once per process. */
    suspend fun initialize()

    /** Values persisted right now, including ones the flows have not emitted yet. */
    suspend fun current(): UserSettings

    suspend fun setGoal(steps: Int): Result<Unit>

    suspend fun setWeight(kilograms: Float): Result<Unit>

    suspend fun setStepLength(centimeters: Float): Result<Unit>

    suspend fun setSensitivity(points: Int): Result<Unit>

    suspend fun setTrackingPaused(paused: Boolean): Result<Unit>

    suspend fun setCrashReportsOptOut(optOut: Boolean): Result<Unit>

    suspend fun setAnalyticsOptIn(optIn: Boolean): Result<Unit>

    suspend fun setMapProvider(provider: MapProvider): Result<Unit>

    suspend fun setRouteDetail(detail: RouteDetail): Result<Unit>

    suspend fun setCartoApiKey(key: String): Result<Unit>

    suspend fun setGoogleApiKey(key: String): Result<Unit>

    /** Remembers that the first-run explanation of permissions and battery settings was finished. */
    suspend fun setOnboardingCompleted(completed: Boolean): Result<Unit>

    /** Remembers whether the report's 30-day list shows days with zero steps. */
    suspend fun setShowEmptyDays(show: Boolean): Result<Unit>

    /** Remembers the user's explicit opt-in to Health Connect import/export. */
    suspend fun setHealthConnectEnabled(enabled: Boolean): Result<Unit>

    /** Switches the launcher icon and remembers the choice only after the platform applied it. */
    suspend fun setAppIcon(icon: AppIcon): Result<Unit>

    /** Applies and stores the app language chosen by the user. */
    suspend fun setAppLanguage(language: AppLanguage): Result<Unit>

    /** Resets every setting to the product default, including the launcher icon. */
    suspend fun resetToDefaults(): Result<Unit>

    companion object {
        /**
         * Version of the persisted schema. Stored in the proto file; the legacy import runs only
         * while the stored value is lower. Bump it together with any breaking proto change.
         */
        const val SCHEMA_VERSION = 1
    }
}
