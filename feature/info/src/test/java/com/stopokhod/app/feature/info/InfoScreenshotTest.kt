package com.stopokhod.app.feature.info

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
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
class InfoScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private val capabilities =
        DeviceCapabilities(
            hasStepCounter = true,
            hasStepDetector = true,
            hasAccelerometer = true,
            hasSignificantMotion = false,
            hasGyroscope = true,
            hasHeartRate = false,
            stepSensorName = "LSM6DSO Step Counter",
            stepSensorVendor = "STMicroelectronics",
        )

    private val state =
        InfoUiState(
            tracking = TrackingState.Running(StepSourceType.STEP_COUNTER),
            capabilities = capabilities,
            about = AboutUiState(version = "1.2.0 (3)"),
        )

    private fun capture(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) {
        rule.setContent {
            InfoThemed(dark = dark, fontScale = fontScale) {
                InfoScreen(state = state, onBack = {})
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$name.png")
    }

    @Test
    fun `info about with an available update`() {
        rule.setContent {
            InfoThemed(dark = false, fontScale = 1f) {
                InfoScreen(
                    state =
                        state.copy(
                            about =
                                AboutUiState(
                                    version = "1.2.0 (3)",
                                    updateStatus = UpdateStatus.UPDATE_AVAILABLE,
                                    latestVersion = "1.3.0",
                                    releaseUrl = "https://github.com/ruchej-dev/stopokhod/releases/tag/v1.3.0",
                                ),
                        ),
                    onBack = {},
                )
            }
        }
        rule.onNodeWithTag("info_about").performScrollTo()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("info_en_light_about.png")
    }

    @Test
    fun `info en light font 100`() = capture("info_en_light_100")

    @Test
    fun `info en light font 200`() = capture("info_en_light_200", fontScale = 2f)

    @Test
    fun `info en dark font 100`() = capture("info_en_dark_100", dark = true)

    @Test
    fun `info en dark font 200`() = capture("info_en_dark_200", dark = true, fontScale = 2f)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `info ru light font 100`() = capture("info_ru_light_100")

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `info ru light font 200`() = capture("info_ru_light_200", fontScale = 2f)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `info ru dark font 100`() = capture("info_ru_dark_100", dark = true)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `info ru dark font 200`() = capture("info_ru_dark_200", dark = true, fontScale = 2f)
}

@Composable
private fun InfoThemed(
    dark: Boolean,
    fontScale: Float,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current.density
    CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
        StopokhodTheme(darkTheme = dark) {
            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                content()
            }
        }
    }
}
