package com.stopokhod.app.core.data.settings

import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight

/**
 * Maps the persisted proto to and from [UserSettings].
 *
 * Proto3 scalars have no presence, so `0` is read as "not set" and replaced by the product
 * default before the value class validates it. Every write stamps
 * [SettingsRepository.SCHEMA_VERSION], which is what makes the one-time SharedPreferences
 * migration idempotent.
 */
internal fun Settings.toUserSettings(): UserSettings =
    UserSettings(
        goal = if (goal > 0) Goal.of(goal) else Goal.Default,
        weight = if (weightKg > 0f) Weight.of(weightKg) else Weight.Default,
        stepLength = if (stepLengthCm > 0f) StepLength.of(stepLengthCm) else StepLength.Default,
        sensitivity = if (sensitivity > 0) Sensitivity.of(sensitivity) else Sensitivity.Default,
        appIcon = appIcon.toDomain(),
        trackingPaused = trackingPaused,
        crashReportsOptOut = crashReportsOptOut,
        analyticsOptIn = analyticsOptIn,
    )

internal fun UserSettings.toProto(schemaVersion: Int = SettingsRepository.SCHEMA_VERSION): Settings =
    Settings
        .newBuilder()
        .setSchemaVersion(schemaVersion)
        .setGoal(goal.steps)
        .setWeightKg(weight.kilograms)
        .setStepLengthCm(stepLength.centimeters)
        .setSensitivity(sensitivity.value)
        .setAppIcon(appIcon.toProto())
        .setTrackingPaused(trackingPaused)
        .setCrashReportsOptOut(crashReportsOptOut)
        .setAnalyticsOptIn(analyticsOptIn)
        .build()

private fun AppIcon.toProto(): AppIconVariant =
    when (this) {
        AppIcon.WARM -> AppIconVariant.APP_ICON_VARIANT_WARM
        AppIcon.BADGE -> AppIconVariant.APP_ICON_VARIANT_BADGE
        AppIcon.CHIBI -> AppIconVariant.APP_ICON_VARIANT_CHIBI
        AppIcon.HEAD -> AppIconVariant.APP_ICON_VARIANT_HEAD
    }

private fun AppIconVariant.toDomain(): AppIcon =
    when (this) {
        AppIconVariant.APP_ICON_VARIANT_WARM -> AppIcon.WARM

        AppIconVariant.APP_ICON_VARIANT_BADGE -> AppIcon.BADGE

        AppIconVariant.APP_ICON_VARIANT_CHIBI -> AppIcon.CHIBI

        AppIconVariant.APP_ICON_VARIANT_HEAD -> AppIcon.HEAD

        // UNSPECIFIED (fresh file) and UNRECOGNIZED (written by a newer version).
        else -> AppIcon.DEFAULT
    }
