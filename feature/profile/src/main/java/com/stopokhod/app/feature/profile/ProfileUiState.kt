package com.stopokhod.app.feature.profile

import androidx.compose.runtime.Immutable
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight

/** Everything the profile screen renders: the user's editable personal parameters. */
@Immutable
data class ProfileUiState(
    val goal: Goal = Goal.Default,
    val weight: Weight = Weight.Default,
    val stepLength: StepLength = StepLength.Default,
    val sensitivity: Sensitivity = Sensitivity.Default,
    val saveFailed: Boolean = false,
) {
    companion object {
        fun from(
            settings: UserSettings,
            saveFailed: Boolean,
        ): ProfileUiState =
            ProfileUiState(
                goal = settings.goal,
                weight = settings.weight,
                stepLength = settings.stepLength,
                sensitivity = settings.sensitivity,
                saveFailed = saveFailed,
            )
    }
}
