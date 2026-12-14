package com.stopokhod.app.ui.profile

import androidx.compose.runtime.Immutable
import com.stopokhod.app.data.DeviceCapabilities
import com.stopokhod.app.data.Goal
import com.stopokhod.app.data.Sensitivity
import com.stopokhod.app.data.StepLength
import com.stopokhod.app.data.StepSourceType
import com.stopokhod.app.data.Weight
import com.stopokhod.app.domain.UserSettings

/** Everything the profile screen renders: the user's settings and what the device can do. */
@Immutable
data class ProfileUiState(
    val goal: Goal = Goal.Default,
    val weight: Weight = Weight.Default,
    val stepLength: StepLength = StepLength.Default,
    val sensitivity: Sensitivity = Sensitivity.Default,
    val source: StepSourceType = StepSourceType.NONE,
    val capabilities: DeviceCapabilities,
) {
    companion object {
        fun from(
            settings: UserSettings,
            source: StepSourceType,
            capabilities: DeviceCapabilities,
        ): ProfileUiState =
            ProfileUiState(
                goal = settings.goal,
                weight = settings.weight,
                stepLength = settings.stepLength,
                sensitivity = settings.sensitivity,
                source = source,
                capabilities = capabilities,
            )
    }
}
