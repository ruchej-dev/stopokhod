package com.stopokhod.app.ui.settings

import androidx.compose.runtime.Immutable
import com.stopokhod.app.data.AppIcon
import com.stopokhod.app.data.Goal
import com.stopokhod.app.data.Sensitivity
import com.stopokhod.app.data.StepLength
import com.stopokhod.app.data.Weight
import com.stopokhod.app.domain.UserSettings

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
) {
    companion object {
        fun from(
            settings: UserSettings,
            saveFailed: Boolean,
            iconChangeFailed: Boolean,
        ): SettingsUiState =
            SettingsUiState(
                goal = settings.goal,
                weight = settings.weight,
                stepLength = settings.stepLength,
                sensitivity = settings.sensitivity,
                appIcon = settings.appIcon,
                saveFailed = saveFailed,
                iconChangeFailed = iconChangeFailed,
            )
    }
}
