package com.stopokhod.app.feature.profile

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import kotlinx.collections.immutable.persistentListOf

/** Edge states of the calibration screen for previews and design review (docs/AGENTS.md §4 rule 20). */
class CalibrationStateProvider : PreviewParameterProvider<CalibrationUiState> {
    override val values =
        sequenceOf(
            CalibrationUiState(),
            CalibrationUiState(
                currentStepLengthCm = 78.4f,
                isDefault = false,
                saved = true,
                rounds =
                    persistentListOf(
                        CalibrationRoundUi(1, 100f, 128, 78.1f),
                        CalibrationRoundUi(2, 100f, 127, 78.7f),
                    ),
                summary = CalibrationSummaryUi(stepLengthCm = 78.4f, spreadPercent = 0.77f, rounds = 2),
            ),
            CalibrationUiState(
                running = true,
                runSteps = 64,
                runElapsedMs = 43_000L,
            ),
            CalibrationUiState(
                currentStepLengthCm = 78.4f,
                isDefault = false,
                error = CalibrationError.OutOfRange(12.5f),
            ),
        )
}

@Preview(name = "Calibration · light", showBackground = true, widthDp = 360, heightDp = 900)
@Preview(
    name = "Calibration · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Preview(name = "Calibration · ru", showBackground = true, widthDp = 360, heightDp = 900, locale = "ru")
@Preview(name = "Calibration · font 200%", showBackground = true, widthDp = 360, heightDp = 900, fontScale = 2f)
@Composable
private fun CalibrationScreenPreview(
    @PreviewParameter(CalibrationStateProvider::class) state: CalibrationUiState,
) {
    StopokhodTheme {
        CalibrationScreen(state = state, actions = CalibrationActions(), onBack = {})
    }
}
