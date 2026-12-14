package com.stopokhod.app.data.settings

import com.stopokhod.app.data.AppIcon
import com.stopokhod.app.data.Sensitivity

/**
 * Maps the persisted proto to and from [UserSettings].
 *
 * Proto3 scalars have no presence, so `0` is read as "not set" and replaced by the product
 * default. Every write stamps [SettingsRepository.SCHEMA_VERSION], which is what makes the one-time
 * SharedPreferences migration idempotent.
 */
internal fun Settings.toUserSettings(): UserSettings =
    UserSettings(
        goal = goal.takeIf { it > 0 } ?: UserSettings.DEFAULT_GOAL,
        weightKg = weightKg.takeIf { it > 0f } ?: UserSettings.DEFAULT_WEIGHT_KG,
        stepLengthCm = stepLengthCm.takeIf { it > 0f } ?: UserSettings.DEFAULT_STEP_LENGTH_CM,
        sensitivity = sensitivity.takeIf { it > 0 } ?: Sensitivity.DEFAULT,
        appIcon = appIcon.toDomain(),
    )

internal fun UserSettings.toProto(schemaVersion: Int = SettingsRepository.SCHEMA_VERSION): Settings =
    Settings
        .newBuilder()
        .setSchemaVersion(schemaVersion)
        .setGoal(goal)
        .setWeightKg(weightKg)
        .setStepLengthCm(stepLengthCm)
        .setSensitivity(sensitivity)
        .setAppIcon(appIcon.toProto())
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
