package com.stopokhod.app.feature.profile

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import kotlinx.collections.immutable.persistentListOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Reference screenshots of the step length calibration screen (docs/REFACTOR_PLAN.md R4.3). */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "en-w411dp-h891dp-xhdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CalibrationScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private fun capture(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) {
        rule.setContent {
            CalibrationThemed(dark = dark, fontScale = fontScale) {
                CalibrationScreen(
                    state =
                        CalibrationUiState(
                            currentStepLengthCm = 78.4f,
                            isDefault = false,
                            rounds =
                                persistentListOf(
                                    CalibrationRoundUi(1, 100f, 128, 78.1f),
                                    CalibrationRoundUi(2, 100f, 127, 78.7f),
                                ),
                            summary = CalibrationSummaryUi(stepLengthCm = 78.4f, spreadPercent = 0.77f, rounds = 2),
                        ),
                    actions = CalibrationActions(),
                    onBack = {},
                )
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$name.png")
    }

    @Test
    fun `calibration en light font 100`() = capture("calibration_en_light_100")

    @Test
    fun `calibration en light font 200`() = capture("calibration_en_light_200", fontScale = 2f)

    @Test
    fun `calibration en dark font 100`() = capture("calibration_en_dark_100", dark = true)

    @Test
    fun `calibration en dark font 200`() = capture("calibration_en_dark_200", dark = true, fontScale = 2f)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `calibration ru light font 100`() = capture("calibration_ru_light_100")

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `calibration ru light font 200`() = capture("calibration_ru_light_200", fontScale = 2f)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `calibration ru dark font 100`() = capture("calibration_ru_dark_100", dark = true)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `calibration ru dark font 200`() = capture("calibration_ru_dark_200", dark = true, fontScale = 2f)
}

@Composable
private fun CalibrationThemed(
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
