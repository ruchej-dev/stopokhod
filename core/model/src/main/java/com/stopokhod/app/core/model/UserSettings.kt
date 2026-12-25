package com.stopokhod.app.core.model

import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.Weight

/**
 * User settings as the rest of the app sees them: validated domain values with product defaults.
 *
 * The persisted form is the generated `Settings` proto; this class is the boundary that keeps
 * proto types inside the data layer. Ranges live in the value classes, slider steps in
 * `SettingsSpec`, so storage and UI cannot drift apart (docs/REFACTOR_PLAN.md R2.3).
 */
data class UserSettings(
    val goal: Goal = Goal.Default,
    val weight: Weight = Weight.Default,
    val stepLength: StepLength = StepLength.Default,
    val sensitivity: Sensitivity = Sensitivity.Default,
    val appIcon: AppIcon = AppIcon.DEFAULT,
    /** True when the user explicitly stopped counting; automatic starters must respect it. */
    val trackingPaused: Boolean = false,
    /** Opt-out of local-only crash reports; enabled by default (docs/REFACTOR_PLAN.md R4.5). */
    val crashReportsOptOut: Boolean = false,
    /** Opt-in to anonymous local analytics events; disabled by default. */
    val analyticsOptIn: Boolean = false,
    /** Selected UI language; first launch detects it from the system language. */
    val appLanguage: AppLanguage = AppLanguage.DEFAULT,
    /** Tile map provider used for the workout route map. */
    val mapProvider: MapProvider = MapProvider.OPEN_STREET_MAP,
    /** How often the workout route writes a location point. */
    val routeDetail: RouteDetail = RouteDetail.NORMAL,
    /** Optional user-provided CARTO Basemaps API key; empty when not configured. */
    val cartoApiKey: String = "",
    /** Optional user-provided Google Maps Platform API key (Map Tiles API). */
    val googleApiKey: String = "",
    /** True once the first-run explanation of permissions and battery settings was finished. */
    val onboardingCompleted: Boolean = false,
    /** True when the report's 30-day list also shows days with zero steps. */
    val showEmptyDays: Boolean = false,
    /** True only when the user explicitly enabled Health Connect import/export. */
    val healthConnectEnabled: Boolean = false,
    /** Rejects GPS jumps and smooths recorded routes; enabled by default. */
    val routeCorrectionEnabled: Boolean = true,
    /** Records accelerometer motion per chart sample during workouts; enabled by default. */
    val recordAccelerometer: Boolean = true,
    /** Offers a pause after a long rest and warns about a silent step sensor; enabled by default. */
    val workoutRemindersEnabled: Boolean = true,
    /** Samples the accelerometer at 50 Hz instead of 10 Hz during workouts; off by default. */
    val highFrequencyMotionEnabled: Boolean = false,
    /** Days a deleted workout stays in the trash before it is purged; capped at 7 days. */
    val trashRetentionDays: Int = TrashSpec.DEFAULT_RETENTION_DAYS,
    /** Last corrected lap length of a circle, pre-filled into the Laps workout plan. */
    val lapLengthMeters: Float = WorkoutPlanSpec.DEFAULT_LAP_LENGTH_METERS,
    /** Preferred unit for workout distances and route lengths. */
    val distanceUnit: DistanceUnit = DistanceUnit.KM,
    /** Last selected workout kind in the start plan (W14). */
    val workoutKind: WorkoutKind = WorkoutKind.FREE,
    /** Last automatic-lap switch state in the Laps workout plan (default on). */
    val workoutAutoLap: Boolean = true,
    /** Last goal laps of the Laps plan; null means no goal. */
    val workoutGoalLaps: Int? = WorkoutPlanSpec.DEFAULT_GOAL_LAPS,
    /** Last route-recording switch state in the start plan. */
    val workoutRecordRoute: Boolean = false,
    /** Last GPS distance/speed switch state in the Free plan. */
    val workoutUseGpsDistance: Boolean = false,
)
