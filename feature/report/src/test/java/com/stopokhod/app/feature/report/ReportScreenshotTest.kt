package com.stopokhod.app.feature.report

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
import com.stopokhod.app.core.model.BuildReport
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.Weight
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Reference screenshots: en/ru × light/dark × font scale 100/200% (docs/REFACTOR_PLAN.md R4.3). */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "en-w411dp-h891dp-xhdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReportScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private val today = LocalDate.of(2024, 5, 15)
    private val state =
        BuildReport()
            .of(
                history =
                    (1L..29L).map { day ->
                        StepDay(today.minusDays(day), ((day * 733) % 11_000).toInt())
                    },
                today = StepDay(today, 7_500),
            ).toUiState(Goal.of(10_000), Weight.Default, StepLength.Default)

    private fun capture(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) {
        rule.setContent {
            ReportThemed(dark = dark, fontScale = fontScale) {
                ReportScreen(state = state)
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$name.png")
    }

    @Test
    @Config(qualifiers = "ru-w411dp-h731dp-420dpi")
    fun `rustore report ru`() = capture("rustore_report_ru")

    @Test
    fun `report en light font 100`() = capture("report_en_light_100")

    @Test
    fun `report en light font 200`() = capture("report_en_light_200", fontScale = 2f)

    @Test
    fun `report en dark font 100`() = capture("report_en_dark_100", dark = true)

    @Test
    fun `report en dark font 200`() = capture("report_en_dark_200", dark = true, fontScale = 2f)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `report ru light font 100`() = capture("report_ru_light_100")

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `report ru light font 200`() = capture("report_ru_light_200", fontScale = 2f)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `report ru dark font 100`() = capture("report_ru_dark_100", dark = true)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `report ru dark font 200`() = capture("report_ru_dark_200", dark = true, fontScale = 2f)
}

@Composable
private fun ReportThemed(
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
