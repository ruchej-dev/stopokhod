package com.stopokhod.app.feature.settings

import androidx.compose.runtime.Immutable
import com.stopokhod.app.core.data.diagnostics.CrashReport
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.AppLanguage
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight

/** State of the user-triggered update check in the About section. */
enum class UpdateStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    FAILED,
}

/** "About" section: installed version and the result of the latest GitHub update check. */
@Immutable
data class AboutUiState(
    val version: String = "",
    val updateStatus: UpdateStatus = UpdateStatus.IDLE,
    val latestVersion: String? = null,
    val releaseUrl: String? = null,
)

/** Outcome of the last export or "delete all data" action, shown on the settings screen. */
@Immutable
data class DataActionState(
    val exportFailed: Boolean = false,
    val exportedDays: Int? = null,
    val deleteFailed: Boolean = false,
    val dataDeleted: Boolean = false,
)

/**
 * Everything the settings screen renders, including the two failure flags: the screen has to say
 * that a write failed instead of showing a value that was never stored (docs/AUDIT.md L2).
 */
@Immutable
data class SettingsUiState(
    val goal: Goal = Goal.Default,
    val weight: Weight = Weight.Default,
    val stepLength: StepLength = StepLength.Default,
    val sensitivity: Sensitivity = Sensitivity.Default,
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
    val about: AboutUiState = AboutUiState(),
) {
    companion object {
        fun from(
            settings: UserSettings,
            saveFailed: Boolean,
            iconChangeFailed: Boolean,
            lastCrash: CrashReport?,
            dataAction: DataActionState = DataActionState(),
            languageChangeFailed: Boolean = false,
            about: AboutUiState = AboutUiState(),
        ): SettingsUiState =
            SettingsUiState(
                goal = settings.goal,
                weight = settings.weight,
                stepLength = settings.stepLength,
                sensitivity = settings.sensitivity,
                appIcon = settings.appIcon,
                appLanguage = settings.appLanguage,
                saveFailed = saveFailed,
                iconChangeFailed = iconChangeFailed,
                languageChangeFailed = languageChangeFailed,
                crashReportsOptOut = settings.crashReportsOptOut,
                analyticsOptIn = settings.analyticsOptIn,
                lastCrash = lastCrash,
                dataAction = dataAction,
                about = about,
            )
    }
}
