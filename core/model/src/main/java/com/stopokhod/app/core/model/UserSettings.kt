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
)
