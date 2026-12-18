package com.stopokhod.app.feature.today

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.TrackingState

/** Edge states of the Today screen for previews and design review (docs/AUDIT.md B11). */
class TodayStateProvider : PreviewParameterProvider<TodayUiState> {
    override val values =
        sequenceOf(
            TodayUiState(
                steps = 6_500,
                goal = Goal.of(10_000),
                progress = 0.65f,
                percent = 65,
                distanceKm = 4.875f,
                caloriesKcal = 171,
                tracking = TrackingState.Running(StepSourceType.STEP_COUNTER),
                streakDays = 5,
            ),
            TodayUiState(
                steps = 12_345,
                goal = Goal.of(10_000),
                progress = 1.2345f,
                percent = 123,
                distanceKm = 9.26f,
                caloriesKcal = 324,
                tracking = TrackingState.Running(StepSourceType.ACCELEROMETER),
                streakDays = 12,
                goalReached = true,
            ),
            TodayUiState(tracking = TrackingState.Stopped),
            TodayUiState(tracking = TrackingState.NoSensor),
            TodayUiState(tracking = TrackingState.PermissionRequired),
            TodayUiState(
                steps = 47,
                tracking = TrackingState.Running(StepSourceType.STEP_COUNTER),
                debugRecording = true,
            ),
        )
}

@Preview(name = "Today · light", showBackground = true, widthDp = 360, heightDp = 800)
@Preview(
    name = "Today · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 800,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Preview(name = "Today · ru", showBackground = true, widthDp = 360, heightDp = 800, locale = "ru")
@Preview(name = "Today · font 200%", showBackground = true, widthDp = 360, heightDp = 800, fontScale = 2f)
@Composable
private fun TodayScreenPreview(
    @PreviewParameter(TodayStateProvider::class) state: TodayUiState,
) {
    StopokhodTheme {
        TodayScreen(
            state = state,
            onOpenSettings = {},
            onStartTracking = {},
            onStopTracking = {},
        )
    }
}
