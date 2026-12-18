package com.stopokhod.app.feature.info

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.TrackingState
import com.stopokhod.app.core.sensor.DeviceCapabilities
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** State coverage of the Info screen: how it works, capabilities and the update check. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "w411dp-h891dp-xhdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InfoScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var updateChecks = 0
    private var batterySettings = 0
    private var supportOpened = 0
    private val capabilities =
        DeviceCapabilities(
            hasStepCounter = true,
            hasStepDetector = false,
            hasAccelerometer = true,
            hasSignificantMotion = false,
            hasGyroscope = true,
            hasHeartRate = false,
            stepSensorName = "Fake counter",
            stepSensorVendor = "Fake vendor",
        )

    private fun setState(state: InfoUiState) {
        rule.setContent {
            StopokhodTheme {
                InfoScreen(
                    state = state,
                    onBack = {},
                    onOpenBatterySettings = { batterySettings++ },
                    onCheckUpdates = { updateChecks++ },
                    onOpenSupport = { supportOpened++ },
                )
            }
        }
    }

    @Test
    fun `running source, notes and capabilities are shown`() {
        setState(
            InfoUiState(
                tracking = TrackingState.Running(StepSourceType.STEP_COUNTER),
                capabilities = capabilities,
                about = AboutUiState(version = "1.2.0 (3)"),
            ),
        )

        rule.onNodeWithTag("info_screen").assertIsDisplayed()
        rule.onNodeWithTag("info_history_note").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("info_battery_note").performScrollTo().assertIsDisplayed()
        rule
            .onNodeWithText(context.getString(R.string.info_sensor_info, "Fake counter", "Fake vendor"))
            .performScrollTo()
            .assertIsDisplayed()
        rule
            .onNodeWithText(context.getString(R.string.info_about_version, "1.2.0 (3)"))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `stopped tracking shows the guidance to start on Today`() {
        setState(InfoUiState(tracking = TrackingState.Stopped, capabilities = capabilities))

        rule
            .onNodeWithText(context.getString(R.string.info_tracking_off_desc))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `checking for updates reaches the callback and shows an available update`() {
        setState(
            InfoUiState(
                capabilities = capabilities,
                about =
                    AboutUiState(
                        version = "1.2.0 (3)",
                        updateStatus = UpdateStatus.UPDATE_AVAILABLE,
                        latestVersion = "1.3.0",
                        releaseUrl = "https://github.com/ruchej-dev/stopokhod/releases/tag/v1.3.0",
                    ),
            ),
        )

        rule.onNodeWithTag("info_check_updates").performScrollTo().performClick()
        assertEquals(1, updateChecks)
        rule
            .onNodeWithText(context.getString(R.string.info_update_available, "1.3.0"))
            .performScrollTo()
            .assertIsDisplayed()
        rule.onNodeWithTag("info_open_release").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `about has a support project button`() {
        setState(InfoUiState(capabilities = capabilities))

        rule.onNodeWithTag("info_support").performScrollTo().performClick()

        assertEquals(1, supportOpened)
    }

    @Test
    fun `the battery settings button opens the system screen`() {
        setState(InfoUiState(capabilities = capabilities))

        rule.onNodeWithTag("info_battery_settings").performScrollTo().performClick()

        assertEquals(1, batterySettings)
    }

    @Test
    fun `the workout help block expands and collapses as a whole section`() {
        setState(InfoUiState(capabilities = capabilities))

        rule.onNodeWithTag("info_workout_help_0").assertDoesNotExist()
        rule.onNodeWithTag("info_workout_help_toggle").performScrollTo().performClick()
        rule.onNodeWithTag("info_workout_help_4").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("info_workout_help_toggle").performClick()
        rule.onNodeWithTag("info_workout_help_0").assertDoesNotExist()
    }

    @Test
    fun `how it works collapses its whole block, not single paragraphs`() {
        setState(
            InfoUiState(
                tracking = TrackingState.Running(StepSourceType.STEP_COUNTER),
                capabilities = capabilities,
            ),
        )

        rule.onNodeWithTag("info_history_note").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("info_how_it_works_toggle").performScrollTo().performClick()
        rule.onNodeWithTag("info_history_note").assertDoesNotExist()
        rule.onNodeWithTag("info_how_it_works").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("info_how_it_works_toggle").performClick()
        rule.onNodeWithTag("info_history_note").performScrollTo().assertIsDisplayed()
    }
}
