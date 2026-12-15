package com.stopokhod.app.feature.info

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.StepDebugEvent
import com.stopokhod.app.core.model.StepDebugEventKind
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.TrackingState

/** Recording/stopped states of the secret debug screen for previews. */
class DebugStateProvider : PreviewParameterProvider<DebugUiState> {
    override val values =
        sequenceOf(
            DebugUiState(
                loaded = true,
                enabled = true,
                startedAtMs = 1_797_322_900_000,
                eventsCount = 3,
                stepsAdded = 65,
                stationarySteps = 65,
                motionEvents = 1,
                rawStart = 527f,
                rawLast = 592f,
                todaySteps = 65,
                lastEventAtMs = 1_797_347_000_000,
                tracking = TrackingState.Running(StepSourceType.STEP_COUNTER),
                events =
                    listOf(
                        StepDebugEvent(
                            timestampMs = 1_797_347_000_000,
                            kind = StepDebugEventKind.RAW_COUNTER,
                            raw = 592f,
                            delta = 65,
                            todaySteps = 65,
                            motion = 0.04f,
                        ),
                        StepDebugEvent(
                            timestampMs = 1_797_347_060_000,
                            kind = StepDebugEventKind.MOTION,
                            raw = null,
                            delta = 0,
                            todaySteps = 65,
                            motion = 0.11f,
                        ),
                        StepDebugEvent(
                            timestampMs = 1_797_347_120_000,
                            kind = StepDebugEventKind.STEP_DELTA,
                            raw = null,
                            delta = 1,
                            todaySteps = 66,
                            motion = 2.4f,
                        ),
                    ),
            ),
            DebugUiState(
                loaded = true,
                enabled = false,
                tracking = TrackingState.Stopped,
            ),
        )
}

@Preview(name = "Debug · light", showBackground = true, widthDp = 360, heightDp = 1200)
@Preview(
    name = "Debug · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 1200,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Preview(name = "Debug · ru", showBackground = true, widthDp = 360, heightDp = 1200, locale = "ru")
@Preview(name = "Debug · font 200%", showBackground = true, widthDp = 360, heightDp = 1200, fontScale = 2f)
@Composable
private fun DebugScreenPreview(
    @PreviewParameter(DebugStateProvider::class) state: DebugUiState,
) {
    StopokhodTheme {
        DebugScreen(state = state, onBack = {})
    }
}
