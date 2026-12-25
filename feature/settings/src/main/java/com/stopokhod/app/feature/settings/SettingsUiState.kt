package com.stopokhod.app.feature.settings

import androidx.compose.runtime.Immutable
import com.stopokhod.app.core.data.DataExportSummary
import com.stopokhod.app.core.data.DataImportSummary
import com.stopokhod.app.core.data.diagnostics.CrashReport
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.AppLanguage
import com.stopokhod.app.core.model.DistanceUnit
import com.stopokhod.app.core.model.MapProvider
import com.stopokhod.app.core.model.RouteDetail
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.UserSettings
import java.time.LocalDate

/** Outcome of the last export, import or "delete all data" action, shown on the settings screen. */
@Immutable
data class DataActionState(
    val exportFailed: Boolean = false,
    val exportedDays: Int? = null,
    val importedDays: Int? = null,
    val importFailed: Boolean = false,
    val exportedWorkouts: Int? = null,
    val dataExportFailed: Boolean = false,
    val exportedRoutes: Int? = null,
    val routesExportFailed: Boolean = false,
    val exportSummary: DataExportSummary? = null,
    val dataImportSummary: DataImportSummary? = null,
    val dataImportFailed: Boolean = false,
)

/** A JSON backup that was read and validated, waiting for the user's confirmation. */
@Immutable
data class JsonImportPreview(
    val days: Int,
    val firstDate: LocalDate?,
    val lastDate: LocalDate?,
    val workouts: Int,
    val routes: Int,
    val hasSettings: Boolean,
)

/** A CSV file that was read and validated, waiting for the user's confirmation. */
@Immutable
data class ImportPreview(
    val days: Int,
    val firstDate: LocalDate,
    val lastDate: LocalDate,
)

/**
 * Everything the settings screen renders, including the failure flags: the screen has to say
 * that a write failed instead of showing a value that was never stored (docs/AUDIT.md L2).
 */
@Immutable
data class SettingsUiState(
    val appIcon: AppIcon = AppIcon.DEFAULT,
    val appLanguage: AppLanguage = AppLanguage.DEFAULT,
    val saveFailed: Boolean = false,
    val iconChangeFailed: Boolean = false,
    val languageChangeFailed: Boolean = false,
    /** Opt-out of local crash reports; collection is on by default. */
    val crashReportsOptOut: Boolean = false,
    /** Opt-in to anonymous local analytics; off by default. */
    val analyticsOptIn: Boolean = false,
    val lastCrash: CrashReport? = null,
    val dataAction: DataActionState = DataActionState(),
    val mapProvider: MapProvider = MapProvider.OPEN_STREET_MAP,
    val routeDetail: RouteDetail = RouteDetail.NORMAL,
    val routeCorrectionEnabled: Boolean = true,
    val recordAccelerometer: Boolean = true,
    val workoutRemindersEnabled: Boolean = true,
    val highFrequencyMotionEnabled: Boolean = false,
    val cartoApiKey: String = "",
    val googleApiKey: String = "",
    /** Parsed CSV waiting for confirmation; null when no import dialog is open. */
    val pendingImport: ImportPreview? = null,
    val pendingJsonImport: JsonImportPreview? = null,
    val distanceUnit: DistanceUnit = DistanceUnit.KM,
    val sensitivity: Sensitivity = Sensitivity.Default,
) {
    companion object {
        fun from(
            settings: UserSettings,
            saveFailed: Boolean,
            iconChangeFailed: Boolean,
            lastCrash: CrashReport?,
            dataAction: DataActionState = DataActionState(),
            languageChangeFailed: Boolean = false,
            mapProvider: MapProvider = MapProvider.OPEN_STREET_MAP,
            routeDetail: RouteDetail = RouteDetail.NORMAL,
            pendingImport: ImportPreview? = null,
            pendingJsonImport: JsonImportPreview? = null,
        ): SettingsUiState =
            SettingsUiState(
                appIcon = settings.appIcon,
                appLanguage = settings.appLanguage,
                saveFailed = saveFailed,
                iconChangeFailed = iconChangeFailed,
                languageChangeFailed = languageChangeFailed,
                crashReportsOptOut = settings.crashReportsOptOut,
                analyticsOptIn = settings.analyticsOptIn,
                lastCrash = lastCrash,
                dataAction = dataAction,
                mapProvider = settings.mapProvider,
                routeDetail = settings.routeDetail,
                routeCorrectionEnabled = settings.routeCorrectionEnabled,
                recordAccelerometer = settings.recordAccelerometer,
                workoutRemindersEnabled = settings.workoutRemindersEnabled,
                highFrequencyMotionEnabled = settings.highFrequencyMotionEnabled,
                cartoApiKey = settings.cartoApiKey,
                googleApiKey = settings.googleApiKey,
                pendingImport = pendingImport,
                pendingJsonImport = pendingJsonImport,
                distanceUnit = settings.distanceUnit,
                sensitivity = settings.sensitivity,
            )
    }
}
