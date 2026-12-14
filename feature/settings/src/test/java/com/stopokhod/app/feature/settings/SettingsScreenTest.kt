package com.stopokhod.app.feature.settings

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.AppIcon
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** State coverage of the settings screen: controls, error messages and icon selection. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "w411dp-h891dp-xhdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var selectedIcon: AppIcon? = null
    private var resets = 0

    private fun setState(state: SettingsUiState) {
        rule.setContent {
            StopokhodTheme {
                SettingsScreen(
                    state = state,
                    onBack = {},
                    onGoalChange = {},
                    onStepLengthChange = {},
                    onWeightChange = {},
                    onSensitivityChange = {},
                    onAppIconSelect = { selectedIcon = it },
                    onResetToday = { resets++ },
                )
            }
        }
    }

    @Test
    fun `all setting groups are rendered`() {
        setState(SettingsUiState())

        rule.onNodeWithTag("settings_screen").assertIsDisplayed()
        rule.onNodeWithTag("settings_goal").assertIsDisplayed()
        rule.onNodeWithTag("settings_step_length").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("settings_weight").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("settings_sensitivity").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `save and icon failures are visible`() {
        setState(SettingsUiState(saveFailed = true, iconChangeFailed = true))

        rule.onNodeWithText(context.getString(R.string.settings_save_error)).assertIsDisplayed()
        rule.onNodeWithText(context.getString(R.string.settings_icon_error)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `selecting an icon and resetting today reach their callbacks`() {
        setState(SettingsUiState())

        rule.onNodeWithTag("settings_icon_${AppIcon.CHIBI.name}").performScrollTo().performClick()
        assertEquals(AppIcon.CHIBI, selectedIcon)

        rule.onNodeWithTag("settings_reset_today").performScrollTo().performClick()
        assertEquals(1, resets)
    }
}
