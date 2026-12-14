package com.stopokhod.app.feature.info

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.TrackingState
import com.stopokhod.app.core.sensor.DeviceCapabilities

/** Running/stopped and update-check states for Info previews (docs/AUDIT.md B11). */
class InfoStateProvider : PreviewParameterProvider<InfoUiState> {
    override val values =
        sequenceOf(
            InfoUiState(
                tracking = TrackingState.Running(StepSourceType.STEP_COUNTER),
                capabilities = CAPABILITIES,
                about = AboutUiState(version = "1.2.0 (3)"),
            ),
            InfoUiState(
                tracking = TrackingState.Stopped,
                capabilities = CAPABILITIES.copy(hasStepCounter = false, hasStepDetector = false),
                about =
                    AboutUiState(
                        version = "1.2.0 (3)",
                        updateStatus = UpdateStatus.UPDATE_AVAILABLE,
                        latestVersion = "1.3.0",
                        releaseUrl = "https://github.com/ruchej-dev/stopokhod/releases/tag/v1.3.0",
                    ),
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

@Preview(name = "Info · light", showBackground = true, widthDp = 360, heightDp = 1000)
@Preview(
    name = "Info · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 1000,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Preview(name = "Info · ru", showBackground = true, widthDp = 360, heightDp = 1000, locale = "ru")
@Preview(name = "Info · font 200%", showBackground = true, widthDp = 360, heightDp = 1000, fontScale = 2f)
@Composable
private fun InfoScreenPreview(
    @PreviewParameter(InfoStateProvider::class) state: InfoUiState,
) {
    StopokhodTheme {
        InfoScreen(state = state, onBack = {})
    }
}
