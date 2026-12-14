package com.stopokhod.app.feature.settings

import androidx.compose.runtime.Immutable
import com.stopokhod.app.core.data.diagnostics.CrashReport
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight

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
    val saveFailed: Boolean = false,
    val iconChangeFailed: Boolean = false,
    /** Opt-out of local crash reports; collection is on by default. */
    val crashReportsOptOut: Boolean = false,
    /** Opt-in to anonymous local analytics; off by default. */
    val analyticsOptIn: Boolean = false,
    val lastCrash: CrashReport? = null,
) {
    companion object {
        fun from(
            settings: UserSettings,
            saveFailed: Boolean,
            iconChangeFailed: Boolean,
            lastCrash: CrashReport?,
        ): SettingsUiState =
            SettingsUiState(
                goal = settings.goal,
                weight = settings.weight,
                stepLength = settings.stepLength,
                sensitivity = settings.sensitivity,
                appIcon = settings.appIcon,
                saveFailed = saveFailed,
                iconChangeFailed = iconChangeFailed,
                crashReportsOptOut = settings.crashReportsOptOut,
                analyticsOptIn = settings.analyticsOptIn,
                lastCrash = lastCrash,
            )
    }
}
