package com.stopokhod.app.core.data.settings

import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.AppLanguage
import com.stopokhod.app.core.model.DistanceUnit
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.MapProvider
import com.stopokhod.app.core.model.RouteDetail
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.TrashSpec
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import com.stopokhod.app.core.model.WorkoutKind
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

    /** True while GPS route outlier filtering and smoothing are enabled (default). */
    val routeCorrectionEnabled: StateFlow<Boolean>
        get() = DEFAULT_ROUTE_CORRECTION_ENABLED

    /** True while accelerometer motion recording is enabled for workouts (default). */
    val recordAccelerometer: StateFlow<Boolean>
        get() = DEFAULT_ACCELEROMETER_RECORDING

    /** True while rest/sensor-mismatch workout reminders are enabled (default). */
    val workoutRemindersEnabled: StateFlow<Boolean>
        get() = DEFAULT_WORKOUT_REMINDERS

    /** True when the accelerometer samples at 50 Hz during workouts (default off). */
    val highFrequencyMotionEnabled: StateFlow<Boolean>
        get() = DEFAULT_HIGH_FREQUENCY_MOTION

    /** Days a deleted workout stays in the trash before automatic purging (1..7). */
    val trashRetentionDays: StateFlow<Int>
        get() = DEFAULT_TRASH_RETENTION_DAYS

    val mapProvider: StateFlow<MapProvider>

    val routeDetail: StateFlow<RouteDetail>

    /** User-provided CARTO Basemaps API key; empty when not configured. */
    val cartoApiKey: StateFlow<String>

    /** User-provided Google Maps Platform API key; empty when not configured. */
    val googleApiKey: StateFlow<String>

    /** Preferred unit for workout distances and route lengths. */
    val distanceUnit: StateFlow<DistanceUnit>
        get() = DEFAULT_DISTANCE_UNIT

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

    /** Enables or disables GPS route correction. */
    suspend fun setRouteCorrectionEnabled(enabled: Boolean): Result<Unit> = Result.success(Unit)

    /** Enables or disables accelerometer motion recording during workouts. */
    suspend fun setRecordAccelerometer(enabled: Boolean): Result<Unit> = Result.success(Unit)

    /** Enables or disables rest/sensor-mismatch workout reminders. */
    suspend fun setWorkoutRemindersEnabled(enabled: Boolean): Result<Unit> = Result.success(Unit)

    /** Enables or disables 50 Hz accelerometer sampling during workouts. */
    suspend fun setHighFrequencyMotionEnabled(enabled: Boolean): Result<Unit> = Result.success(Unit)

    /** Stores the trash retention window, clamped to 1..7 days. */
    suspend fun setTrashRetentionDays(days: Int): Result<Unit> = Result.success(Unit)

    /** Stores the corrected lap length of the user's circle, clamped to the supported range. */
    suspend fun setLapLengthMeters(meters: Float): Result<Unit> = Result.success(Unit)

    /** Stores the preferred workout distance unit. */
    suspend fun setDistanceUnit(unit: DistanceUnit): Result<Unit> = Result.success(Unit)

    /** Remembers the last workout plan choices so they survive a process restart (W14). */
    suspend fun setWorkoutPlan(
        kind: WorkoutKind,
        autoLap: Boolean,
        goalLaps: Int?,
        recordRoute: Boolean,
        useGpsDistance: Boolean,
    ): Result<Unit> = Result.success(Unit)

    /** Switches the launcher icon and remembers the choice only after the platform applied it. */
    suspend fun setAppIcon(icon: AppIcon): Result<Unit>

    /** Applies and stores the app language chosen by the user. */
    suspend fun setAppLanguage(language: AppLanguage): Result<Unit>

    /** Applies a full settings payload from an imported JSON backup (device API keys are kept). */
    suspend fun applyImported(settings: UserSettings): Result<Unit> = Result.success(Unit)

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

private val DEFAULT_ROUTE_CORRECTION_ENABLED: StateFlow<Boolean> = kotlinx.coroutines.flow.MutableStateFlow(true)
private val DEFAULT_ACCELEROMETER_RECORDING: StateFlow<Boolean> = kotlinx.coroutines.flow.MutableStateFlow(true)
private val DEFAULT_WORKOUT_REMINDERS: StateFlow<Boolean> = kotlinx.coroutines.flow.MutableStateFlow(true)
private val DEFAULT_HIGH_FREQUENCY_MOTION: StateFlow<Boolean> = kotlinx.coroutines.flow.MutableStateFlow(false)
private val DEFAULT_TRASH_RETENTION_DAYS: StateFlow<Int> =
    kotlinx.coroutines.flow.MutableStateFlow(TrashSpec.DEFAULT_RETENTION_DAYS)
private val DEFAULT_DISTANCE_UNIT: StateFlow<DistanceUnit> =
    kotlinx.coroutines.flow.MutableStateFlow(DistanceUnit.KM)
