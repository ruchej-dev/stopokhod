package com.stopokhod.app.feature.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.TrackingState
import com.stopokhod.app.core.sensor.DeviceCapabilities
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Reference screenshots: en/ru × light/dark × font scale 100/200% (docs/REFACTOR_PLAN.md R4.3). */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "en-w411dp-h891dp-xhdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProfileScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private val state =
        ProfileUiState(
            tracking = TrackingState.Running(StepSourceType.STEP_COUNTER),
            capabilities =
                DeviceCapabilities(
                    hasStepCounter = true,
                    hasStepDetector = true,
                    hasAccelerometer = true,
                    hasSignificantMotion = false,
                    hasGyroscope = true,
                    hasHeartRate = false,
                    stepSensorName = "LSM6DSO Step Counter",
                    stepSensorVendor = "STMicroelectronics",
                ),
        )

    private fun capture(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) {
        rule.setContent {
            ProfileThemed(dark = dark, fontScale = fontScale) {
                ProfileScreen(state = state, onOpenSettings = {})
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$name.png")
    }

    @Test
    fun `profile en light font 100`() = capture("profile_en_light_100")

    @Test
    fun `profile en light font 200`() = capture("profile_en_light_200", fontScale = 2f)

    @Test
    fun `profile en dark font 100`() = capture("profile_en_dark_100", dark = true)

    @Test
    fun `profile en dark font 200`() = capture("profile_en_dark_200", dark = true, fontScale = 2f)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `profile ru light font 100`() = capture("profile_ru_light_100")

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `profile ru light font 200`() = capture("profile_ru_light_200", fontScale = 2f)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `profile ru dark font 100`() = capture("profile_ru_dark_100", dark = true)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `profile ru dark font 200`() = capture("profile_ru_dark_200", dark = true, fontScale = 2f)
}

@Composable
private fun ProfileThemed(
    dark: Boolean,
    fontScale: Float,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current.density
    CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
        StopokhodTheme(darkTheme = dark, content = content)
    }
}
