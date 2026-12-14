package com.stopokhod.app.feature.profile

import androidx.compose.runtime.Immutable
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.TrackingState
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import com.stopokhod.app.core.sensor.DeviceCapabilities

/** Everything the profile screen renders: the user's settings and what the device can do. */
@Immutable
data class ProfileUiState(
    val goal: Goal = Goal.Default,
    val weight: Weight = Weight.Default,
    val stepLength: StepLength = StepLength.Default,
    val sensitivity: Sensitivity = Sensitivity.Default,
    val tracking: TrackingState = TrackingState.Idle,
    val capabilities: DeviceCapabilities,
) {
    companion object {
        fun from(
            settings: UserSettings,
            tracking: TrackingState,
            capabilities: DeviceCapabilities,
        ): ProfileUiState =
            ProfileUiState(
                goal = settings.goal,
                weight = settings.weight,
                stepLength = settings.stepLength,
                sensitivity = settings.sensitivity,
                tracking = tracking,
                capabilities = capabilities,
            )
    }
}
