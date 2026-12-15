package com.stopokhod.app.feature.settings

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import kotlinx.collections.immutable.persistentListOf

/** Default, trash and action-result states of the deletion screen for previews. */
class DataDeletionStateProvider : PreviewParameterProvider<DataDeletionUiState> {
    override val values =
        sequenceOf(
            DataDeletionUiState(
                activeWorkouts = 2,
                storage =
                    StorageUiState(
                        databaseBytes = 24L * 1024 * 1024,
                        workoutCount = 2,
                        stepDayCount = 365,
                        oldestWorkout = java.time.LocalDate.of(2024, 1, 10),
                        oldestStep = java.time.LocalDate.of(2024, 1, 1),
                        shouldSuggestArchive = false,
                    ),
                cleanupPreview = CleanupPreviewUiState(workoutCount = 2, stepDayCount = 30),
            ),
            DataDeletionUiState(
                activeWorkouts = 1,
                trash =
                    persistentListOf(
                        TrashWorkoutUi(
                            id = 1,
                            startedAtEpochMs = 1_714_000_000_000L,
                            deletedAtEpochMs = 1_714_086_400_000L,
                            distanceMeters = 1_300f,
                            steps = 1_628,
                            hasRoute = true,
                            remainingDays = 7,
                        ),
                    ),
                action = DeletionActionState(movedToTrash = true),
            ),
            DataDeletionUiState(action = DeletionActionState(failed = true)),
        )
}

@Preview(name = "Delete data · light", showBackground = true, widthDp = 360, heightDp = 1100)
@Preview(
    name = "Delete data · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 1100,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Preview(name = "Delete data · ru", showBackground = true, widthDp = 360, heightDp = 1100, locale = "ru")
@Preview(name = "Delete data · font 200%", showBackground = true, widthDp = 360, heightDp = 1100, fontScale = 2f)
@Composable
private fun DataDeletionScreenPreview(
    @PreviewParameter(DataDeletionStateProvider::class) state: DataDeletionUiState,
) {
    StopokhodTheme {
        DataDeletionScreen(state = state, onBack = {})
    }
}
