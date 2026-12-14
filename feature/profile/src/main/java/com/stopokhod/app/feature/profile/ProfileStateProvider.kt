package com.stopokhod.app.feature.profile

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.TrackingState
import com.stopokhod.app.core.sensor.DeviceCapabilities

/** Running and stopped tracking states for previews (docs/AUDIT.md B11). */
class ProfileStateProvider : PreviewParameterProvider<ProfileUiState> {
    override val values =
        sequenceOf(
            ProfileUiState(
                tracking = TrackingState.Running(StepSourceType.STEP_COUNTER),
                capabilities = CAPABILITIES,
            ),
            ProfileUiState(
                tracking = TrackingState.Stopped,
                capabilities = CAPABILITIES.copy(hasStepCounter = false, hasStepDetector = false),
            ),
        )

    private companion object {
        val CAPABILITIES =
            DeviceCapabilities(
                hasStepCounter = true,
                hasStepDetector = true,
                hasAccelerometer = true,
                hasSignificantMotion = false,
                hasGyroscope = true,
                hasHeartRate = false,
                stepSensorName = "LSM6DSO Step Counter",
                stepSensorVendor = "STMicroelectronics",
            )
    }
}

@Preview(name = "Profile · light", showBackground = true, widthDp = 360, heightDp = 800)
@Preview(
    name = "Profile · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 800,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Preview(name = "Profile · ru", showBackground = true, widthDp = 360, heightDp = 800, locale = "ru")
@Preview(name = "Profile · font 200%", showBackground = true, widthDp = 360, heightDp = 800, fontScale = 2f)
@Composable
private fun ProfileScreenPreview(
    @PreviewParameter(ProfileStateProvider::class) state: ProfileUiState,
) {
    StopokhodTheme {
        ProfileScreen(state = state, onOpenSettings = {})
    }
}
