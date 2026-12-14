package com.stopokhod.app.feature.report

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.BuildReport
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.Weight
import java.time.LocalDate

/** Empty and populated report states for previews (docs/AUDIT.md B11). */
class ReportStateProvider : PreviewParameterProvider<ReportUiState> {
    override val values = sequenceOf(emptyReport(), populatedReport())

    private fun emptyReport(): ReportUiState =
        BuildReport()
            .of(history = emptyList(), today = StepDay(TODAY, 0))
            .toUiState(Goal.Default, Weight.Default, StepLength.Default)

    private fun populatedReport(): ReportUiState {
        val history =
            (1..30).map { daysAgo ->
                StepDay(TODAY.minusDays(daysAgo.toLong()), if (daysAgo % 4 == 0) 0 else 1_500 * (daysAgo % 7))
            }
        return BuildReport()
            .of(history = history, today = StepDay(TODAY, 8_420))
            .toUiState(Goal.Default, Weight.Default, StepLength.Default)
    }

    private companion object {
        val TODAY: LocalDate = LocalDate.of(2026, 12, 15)
    }
}

@Preview(name = "Report · light", showBackground = true, widthDp = 360, heightDp = 800)
@Preview(
    name = "Report · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 800,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Preview(name = "Report · ru", showBackground = true, widthDp = 360, heightDp = 800, locale = "ru")
@Preview(name = "Report · font 200%", showBackground = true, widthDp = 360, heightDp = 800, fontScale = 2f)
@Composable
private fun ReportScreenPreview(
    @PreviewParameter(ReportStateProvider::class) state: ReportUiState,
) {
    StopokhodTheme {
        ReportScreen(state = state, onOpenSettings = {})
    }
}
