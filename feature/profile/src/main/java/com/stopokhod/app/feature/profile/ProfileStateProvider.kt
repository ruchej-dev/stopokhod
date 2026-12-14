package com.stopokhod.app.feature.profile

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.Weight

/** Default and save-error states of the profile screen for previews (docs/AUDIT.md B11). */
class ProfileStateProvider : PreviewParameterProvider<ProfileUiState> {
    override val values =
        sequenceOf(
            ProfileUiState(
                goal = Goal.of(10_000),
                weight = Weight.of(72f),
                stepLength = StepLength.of(75f),
                sensitivity = Sensitivity.of(50),
            ),
            ProfileUiState(saveFailed = true),
        )
}

@Preview(name = "Profile · light", showBackground = true, widthDp = 360, heightDp = 900)
@Preview(
    name = "Profile · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Preview(name = "Profile · ru", showBackground = true, widthDp = 360, heightDp = 900, locale = "ru")
@Preview(name = "Profile · font 200%", showBackground = true, widthDp = 360, heightDp = 900, fontScale = 2f)
@Composable
private fun ProfileScreenPreview(
    @PreviewParameter(ProfileStateProvider::class) state: ProfileUiState,
) {
    StopokhodTheme {
        ProfileScreen(state = state)
    }
}
