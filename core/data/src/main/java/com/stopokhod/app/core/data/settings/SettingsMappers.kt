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
import com.stopokhod.app.core.model.WorkoutPlanSpec

/**
 * Maps the persisted proto to and from [UserSettings].
 *
 * Proto3 scalars have no presence, so `0` is read as "not set" and replaced by the product
 * default before the value class validates it. Every write stamps
 * [SettingsRepository.SCHEMA_VERSION], which is what makes the one-time SharedPreferences
 * migration idempotent.
 */
internal fun Settings.toUserSettings(fallbackLanguage: AppLanguage = AppLanguage.DEFAULT): UserSettings =
    UserSettings(
        goal = if (goal > 0) Goal.of(goal) else Goal.Default,
        weight = if (weightKg > 0f) Weight.of(weightKg) else Weight.Default,
        stepLength = if (stepLengthCm > 0f) StepLength.of(stepLengthCm) else StepLength.Default,
        sensitivity = if (sensitivity > 0) Sensitivity.of(sensitivity) else Sensitivity.Default,
        appIcon = appIcon.toDomain(),
        trackingPaused = trackingPaused,
        crashReportsOptOut = crashReportsOptOut,
        analyticsOptIn = analyticsOptIn,
        appLanguage = appLanguage.toDomain() ?: fallbackLanguage,
        mapProvider = mapProvider.toDomain(),
        routeDetail = routeDetail.toDomain(),
        cartoApiKey = cartoApiKey,
        googleApiKey = googleApiKey,
        onboardingCompleted = onboardingCompleted,
        showEmptyDays = showEmptyDays,
        healthConnectEnabled = healthConnectEnabled,
        routeCorrectionEnabled = !routeCorrectionDisabled,
        recordAccelerometer = !accelerometerRecordingDisabled,
        workoutRemindersEnabled = !workoutRemindersDisabled,
        highFrequencyMotionEnabled = accelerometerHighFrequencyEnabled,
        trashRetentionDays =
            if (trashRetentionDays == 0) {
                TrashSpec.DEFAULT_RETENTION_DAYS
            } else {
                TrashSpec.clampRetentionDays(trashRetentionDays)
            },
        lapLengthMeters =
            if (lapLengthM > 0f) {
                WorkoutPlanSpec.clampLapLength(lapLengthM)
            } else {
                WorkoutPlanSpec.DEFAULT_LAP_LENGTH_METERS
            },
        distanceUnit = distanceUnit.toDomain(),
        workoutKind = workoutKind.toDomain(),
        workoutAutoLap = !workoutAutoLapDisabled,
        workoutGoalLaps = parseWorkoutGoalLaps(workoutGoalLaps),
        workoutRecordRoute = workoutRecordRoute,
        workoutUseGpsDistance = workoutUseGpsDistance,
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
        .setAppLanguage(appLanguage.toProtoVariant())
        .setMapProvider(mapProvider.toProtoVariant())
        .setRouteDetail(routeDetail.toProtoVariant())
        .setCartoApiKey(cartoApiKey)
        .setGoogleApiKey(googleApiKey)
        .setOnboardingCompleted(onboardingCompleted)
        .setShowEmptyDays(showEmptyDays)
        .setHealthConnectEnabled(healthConnectEnabled)
        .setRouteCorrectionDisabled(!routeCorrectionEnabled)
        .setAccelerometerRecordingDisabled(!recordAccelerometer)
        .setWorkoutRemindersDisabled(!workoutRemindersEnabled)
        .setAccelerometerHighFrequencyEnabled(highFrequencyMotionEnabled)
        .setTrashRetentionDays(TrashSpec.clampRetentionDays(trashRetentionDays))
        .setLapLengthM(WorkoutPlanSpec.clampLapLength(lapLengthMeters))
        .setDistanceUnit(distanceUnit.toProtoVariant())
        .setWorkoutKind(workoutKind.toProtoVariant())
        .setWorkoutAutoLapDisabled(!workoutAutoLap)
        .setWorkoutGoalLaps(workoutGoalLapsToProto(workoutGoalLaps))
        .setWorkoutRecordRoute(workoutRecordRoute)
        .setWorkoutUseGpsDistance(workoutUseGpsDistance)
        .build()

internal fun DistanceUnit.toProtoVariant(): DistanceUnitVariant =
    when (this) {
        DistanceUnit.KM -> DistanceUnitVariant.DISTANCE_UNIT_VARIANT_KM
        DistanceUnit.METERS -> DistanceUnitVariant.DISTANCE_UNIT_VARIANT_METERS
    }

private fun DistanceUnitVariant.toDomain(): DistanceUnit =
    when (this) {
        DistanceUnitVariant.DISTANCE_UNIT_VARIANT_METERS -> DistanceUnit.METERS
        else -> DistanceUnit.KM
    }

internal fun AppLanguage.toProtoVariant(): AppLanguageVariant =
    when (this) {
        AppLanguage.ENGLISH -> AppLanguageVariant.APP_LANGUAGE_VARIANT_ENGLISH
        AppLanguage.RUSSIAN -> AppLanguageVariant.APP_LANGUAGE_VARIANT_RUSSIAN
    }

private fun AppLanguageVariant.toDomain(): AppLanguage? =
    when (this) {
        AppLanguageVariant.APP_LANGUAGE_VARIANT_ENGLISH -> AppLanguage.ENGLISH
        AppLanguageVariant.APP_LANGUAGE_VARIANT_RUSSIAN -> AppLanguage.RUSSIAN
        else -> null
    }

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

internal fun MapProvider.toProtoVariant(): MapProviderVariant =
    when (this) {
        MapProvider.OPEN_STREET_MAP -> MapProviderVariant.MAP_PROVIDER_VARIANT_OPEN_STREET_MAP
        MapProvider.OPEN_TOPO_MAP -> MapProviderVariant.MAP_PROVIDER_VARIANT_OPEN_TOPO_MAP
        MapProvider.CARTO_LIGHT -> MapProviderVariant.MAP_PROVIDER_VARIANT_CARTO_LIGHT
        MapProvider.CARTO_DARK -> MapProviderVariant.MAP_PROVIDER_VARIANT_CARTO_DARK
        MapProvider.GOOGLE_MAPS -> MapProviderVariant.MAP_PROVIDER_VARIANT_GOOGLE_MAPS
    }

private fun MapProviderVariant.toDomain(): MapProvider =
    when (this) {
        MapProviderVariant.MAP_PROVIDER_VARIANT_OPEN_TOPO_MAP -> MapProvider.OPEN_TOPO_MAP
        MapProviderVariant.MAP_PROVIDER_VARIANT_CARTO_LIGHT -> MapProvider.CARTO_LIGHT
        MapProviderVariant.MAP_PROVIDER_VARIANT_CARTO_DARK -> MapProvider.CARTO_DARK
        MapProviderVariant.MAP_PROVIDER_VARIANT_GOOGLE_MAPS -> MapProvider.GOOGLE_MAPS
        else -> MapProvider.OPEN_STREET_MAP
    }

internal fun RouteDetail.toProtoVariant(): RouteDetailVariant =
    when (this) {
        RouteDetail.ECONOMY -> RouteDetailVariant.ROUTE_DETAIL_VARIANT_ECONOMY
        RouteDetail.NORMAL -> RouteDetailVariant.ROUTE_DETAIL_VARIANT_NORMAL
        RouteDetail.DETAILED -> RouteDetailVariant.ROUTE_DETAIL_VARIANT_DETAILED
    }

private fun RouteDetailVariant.toDomain(): RouteDetail =
    when (this) {
        RouteDetailVariant.ROUTE_DETAIL_VARIANT_ECONOMY -> RouteDetail.ECONOMY
        RouteDetailVariant.ROUTE_DETAIL_VARIANT_DETAILED -> RouteDetail.DETAILED
        else -> RouteDetail.NORMAL
    }

internal fun WorkoutKind.toProtoVariant(): WorkoutKindVariant =
    when (this) {
        WorkoutKind.FREE -> WorkoutKindVariant.WORKOUT_KIND_VARIANT_FREE
        WorkoutKind.LAPS -> WorkoutKindVariant.WORKOUT_KIND_VARIANT_LAPS
    }

private fun WorkoutKindVariant.toDomain(): WorkoutKind =
    when (this) {
        WorkoutKindVariant.WORKOUT_KIND_VARIANT_LAPS -> WorkoutKind.LAPS
        else -> WorkoutKind.FREE
    }

/** `0` means "not set yet" (default 10), `-1` means the user cleared the goal. */
private fun parseWorkoutGoalLaps(raw: Int): Int? =
    when {
        raw == 0 -> WorkoutPlanSpec.DEFAULT_GOAL_LAPS
        raw < 0 -> null
        else -> raw.coerceIn(WorkoutPlanSpec.GoalLapsRange)
    }

private fun workoutGoalLapsToProto(goalLaps: Int?): Int =
    if (goalLaps == null) {
        -1
    } else {
        goalLaps.coerceIn(WorkoutPlanSpec.GoalLapsRange)
    }
