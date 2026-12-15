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

/** Default, error and diagnostics-detail states of the settings screen for previews (AUDIT B11). */
class SettingsStateProvider : PreviewParameterProvider<SettingsUiState> {
    override val values =
        sequenceOf(
            SettingsUiState(todaySteps = 4_320),
            SettingsUiState(saveFailed = true, iconChangeFailed = true, languageChangeFailed = true),
            SettingsUiState(
                crashReportsOptOut = true,
                analyticsOptIn = true,
                lastCrash = SAMPLE_CRASH,
            ),
        )
}

@Preview(name = "Settings · light", showBackground = true, widthDp = 360, heightDp = 1200)
@Preview(
    name = "Settings · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 1200,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Preview(name = "Settings · ru", showBackground = true, widthDp = 360, heightDp = 1200, locale = "ru")
@Preview(name = "Settings · font 200%", showBackground = true, widthDp = 360, heightDp = 1200, fontScale = 2f)
@Composable
private fun SettingsScreenPreview(
    @PreviewParameter(SettingsStateProvider::class) state: SettingsUiState,
) {
    StopokhodTheme {
        SettingsScreen(
            state = state,
            onBack = {},
            onAppIconSelect = {},
            onSetTodaySteps = {},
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
            onAppIconSelect = {},
            onSetTodaySteps = {},
            onCrashReportsOptOutChange = {},
            onAnalyticsOptInChange = {},
            onClearCrashReport = {},
        )
    }
}
