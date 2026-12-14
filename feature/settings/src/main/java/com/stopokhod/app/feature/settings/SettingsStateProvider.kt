package com.stopokhod.app.feature.settings

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme

/** Default and error states of the settings screen for previews (docs/AUDIT.md B11). */
class SettingsStateProvider : PreviewParameterProvider<SettingsUiState> {
    override val values =
        sequenceOf(
            SettingsUiState(),
            SettingsUiState(saveFailed = true, iconChangeFailed = true),
        )
}

@Preview(name = "Settings · light", showBackground = true, widthDp = 360, heightDp = 900)
@Preview(
    name = "Settings · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Preview(name = "Settings · ru", showBackground = true, widthDp = 360, heightDp = 900, locale = "ru")
@Preview(name = "Settings · font 200%", showBackground = true, widthDp = 360, heightDp = 900, fontScale = 2f)
@Composable
private fun SettingsScreenPreview(
    @PreviewParameter(SettingsStateProvider::class) state: SettingsUiState,
) {
    StopokhodTheme {
        SettingsScreen(
            state = state,
            onBack = {},
            onGoalChange = {},
            onStepLengthChange = {},
            onWeightChange = {},
            onSensitivityChange = {},
            onAppIconSelect = {},
            onResetToday = {},
        )
    }
}
