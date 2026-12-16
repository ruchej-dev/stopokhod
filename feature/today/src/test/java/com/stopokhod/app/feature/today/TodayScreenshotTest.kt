package com.stopokhod.app.feature.today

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
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.TrackingState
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
class TodayScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private val state =
        TodayUiState(
            steps = 7_500,
            goal = Goal.of(10_000),
            progress = 0.75f,
            percent = 75,
            distanceKm = 5.63f,
            caloriesKcal = 199,
            tracking = TrackingState.Running(StepSourceType.STEP_COUNTER),
        )

    private fun capture(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) {
        rule.setContent {
            Themed(dark = dark, fontScale = fontScale) {
                TodayScreen(
                    state = state,
                    onOpenSettings = {},
                    onStartTracking = {},
                    onStopTracking = {},
                    onAddSteps = {},
                    showDebugControls = false,
                )
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$name.png")
    }

    @Test
    @Config(qualifiers = "ru-w411dp-h731dp-420dpi")
    fun `rustore today ru`() {
        val storeState =
            TodayUiState(
                steps = 12_480,
                goal = Goal.of(10_000),
                progress = 1.248f,
                percent = 125,
                distanceKm = 9.36f,
                caloriesKcal = 331,
                tracking = TrackingState.Running(StepSourceType.STEP_COUNTER),
                streakDays = 12,
                goalReached = true,
            )
        rule.setContent {
            Themed(dark = false, fontScale = 1f) {
                TodayScreen(
                    state = storeState,
                    onStartTracking = {},
                    onStopTracking = {},
                    onAddSteps = {},
                    showDebugControls = false,
                )
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("rustore_today_ru.png")
    }

    @Test
    fun `today en light font 100`() = capture("today_en_light_100")

    @Test
    fun `today en light font 200`() = capture("today_en_light_200", fontScale = 2f)

    @Test
    fun `today en dark font 100`() = capture("today_en_dark_100", dark = true)

    @Test
    fun `today en dark font 200`() = capture("today_en_dark_200", dark = true, fontScale = 2f)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `today ru light font 100`() = capture("today_ru_light_100")

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `today ru light font 200`() = capture("today_ru_light_200", fontScale = 2f)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `today ru dark font 100`() = capture("today_ru_dark_100", dark = true)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `today ru dark font 200`() = capture("today_ru_dark_200", dark = true, fontScale = 2f)
}

@Composable
internal fun Themed(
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
