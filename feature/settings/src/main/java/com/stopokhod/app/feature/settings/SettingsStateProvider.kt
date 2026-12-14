package com.stopokhod.app.feature.settings

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.stopokhod.app.core.data.diagnostics.CrashComponent
import com.stopokhod.app.core.data.diagnostics.CrashReport
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import java.time.Instant

internal val SAMPLE_CRASH =
    CrashReport(
        occurredAt = Instant.parse("2024-05-15T10:15:30Z"),
        component = CrashComponent.SERVICE,
        threadName = "main",
        exceptionType = "java.lang.IllegalStateException",
        stackTrace = "java.lang.IllegalStateException\n\tat com.stopokhod.app.Example.run(Example.kt:42)",
        appVersion = "1.0.0 (1)",
    )

/** Default and error states of the settings screen for previews (docs/AUDIT.md B11). */
class SettingsStateProvider : PreviewParameterProvider<SettingsUiState> {
    override val values =
        sequenceOf(
            SettingsUiState(),
            SettingsUiState(saveFailed = true, iconChangeFailed = true, languageChangeFailed = true),
            SettingsUiState(
                crashReportsOptOut = true,
                analyticsOptIn = true,
                lastCrash = SAMPLE_CRASH,
                about =
                    AboutUiState(
                        version = "1.2.0 (3)",
                        updateStatus = UpdateStatus.UPDATE_AVAILABLE,
                        latestVersion = "1.3.0",
                        releaseUrl = "https://github.com/ruchej-dev/stopokhod/releases/tag/v1.3.0",
                    ),
            ),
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

@Preview(
    name = "Settings · diagnostics ru",
    showBackground = true,
    widthDp = 360,
    heightDp = 1600,
    locale = "ru",
)
@Composable
private fun SettingsDiagnosticsPreview() {
    StopokhodTheme {
        SettingsScreen(
            state = SettingsUiState(analyticsOptIn = true, lastCrash = SAMPLE_CRASH),
            onBack = {},
            onGoalChange = {},
            onStepLengthChange = {},
            onWeightChange = {},
            onSensitivityChange = {},
            onAppIconSelect = {},
            onResetToday = {},
            onCrashReportsOptOutChange = {},
            onAnalyticsOptInChange = {},
            onClearCrashReport = {},
        )
    }
}
