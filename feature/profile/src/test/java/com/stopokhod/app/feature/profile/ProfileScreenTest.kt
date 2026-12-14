package com.stopokhod.app.feature.profile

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

/** State coverage of the profile screen: settings, capabilities and running source. */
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
    private var openedSettings = 0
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

    private fun setState(state: ProfileUiState) {
        rule.setContent {
            StopokhodTheme { ProfileScreen(state = state, onOpenSettings = { openedSettings++ }) }
        }
    }

    @Test
    fun `running source and capabilities are shown`() {
        setState(
            ProfileUiState(
                tracking = TrackingState.Running(StepSourceType.STEP_COUNTER),
                capabilities = capabilities,
            ),
        )

        rule.onNodeWithTag("profile_screen").assertIsDisplayed()
        rule
            .onNodeWithText(context.getString(R.string.profile_sensor_info, "Fake counter", "Fake vendor"))
            .performScrollTo()
            .assertIsDisplayed()
        rule
            .onNodeWithText(context.getString(R.string.profile_edit))
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, openedSettings)
    }

    @Test
    fun `how it works explains unrecovered steps and battery savers`() {
        setState(ProfileUiState(tracking = TrackingState.Stopped, capabilities = capabilities))

        rule.onNodeWithTag("profile_history_note").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("profile_battery_note").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `stopped tracking shows the guidance to start on Today`() {
        setState(ProfileUiState(tracking = TrackingState.Stopped, capabilities = capabilities))

        rule.onNodeWithText(context.getString(R.string.profile_tracking_off_desc)).performScrollTo().assertIsDisplayed()
    }
}
