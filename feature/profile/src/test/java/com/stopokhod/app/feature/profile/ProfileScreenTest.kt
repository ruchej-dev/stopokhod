package com.stopokhod.app.feature.profile

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.Sensitivity
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** State coverage of the profile screen: editable sliders, save errors and header actions. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "w411dp-h891dp-xhdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProfileScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var openedInfo = 0
    private var openedSettings = 0
    private var openedCalibration = 0

    private fun setState(state: ProfileUiState) {
        rule.setContent {
            StopokhodTheme {
                ProfileScreen(
                    state = state,
                    onOpenInfo = { openedInfo++ },
                    onOpenSettings = { openedSettings++ },
                    onOpenCalibration = { openedCalibration++ },
                )
            }
        }
    }

    @Test
    fun `all personal parameter sliders are shown`() {
        setState(ProfileUiState())

        rule.onNodeWithTag("profile_screen").assertIsDisplayed()
        rule.onNodeWithTag("profile_goal").assertIsDisplayed()
        rule.onNodeWithTag("profile_step_length").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("profile_weight").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("profile_sensitivity_section_toggle").performScrollTo().performClick()
        rule.onNodeWithTag("profile_sensitivity").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `step length calibration opens from profile`() {
        setState(ProfileUiState())

        rule.onNodeWithTag("profile_calibration_button").performScrollTo().performClick()
        assertEquals(1, openedCalibration)
    }

    @Test
    fun `hub rows open info and settings`() {
        setState(ProfileUiState())

        rule.onNodeWithTag("profile_open_settings").performScrollTo().performClick()
        rule.onNodeWithTag("profile_open_info").performScrollTo().performClick()
        assertEquals(1, openedInfo)
        assertEquals(1, openedSettings)
    }

    @Test
    fun `a failed save is visible as a snackbar`() {
        setState(ProfileUiState(saveFailed = true))
        rule.waitForIdle()

        rule.onNodeWithTag("profile_save_error").assertExists()
    }

    @Test
    fun `the sensitivity band description follows the stored value`() {
        setState(ProfileUiState(sensitivity = Sensitivity.of(95)))

        rule.onNodeWithTag("profile_sensitivity_section_toggle").performScrollTo().performClick()
        rule
            .onNodeWithText(context.getString(R.string.profile_sensitivity_high))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `a slider reports its formatted value to accessibility services`() {
        setState(ProfileUiState())

        rule
            .onNodeWithTag("profile_goal_slider")
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    "10,000",
                ),
            )
    }
}
