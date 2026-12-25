package com.stopokhod.app.feature.workout

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** State coverage of the workout chart: empty state, cursor readout and time-axis zoom. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "w411dp-h891dp-xhdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WorkoutChartTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `an empty chart shows the placeholder`() {
        rule.setContent {
            StopokhodTheme { WorkoutChart(WorkoutChartUi()) }
        }

        rule.onNodeWithTag("workout_chart_empty").assertIsDisplayed()
    }

    @Test
    fun `the chart cursor reads the tapped point`() {
        rule.setContent {
            StopokhodTheme { WorkoutChart(sampleSession(1).toDetailUi().chart) }
        }

        rule.onNodeWithText("52:00", useUnmergedTree = true).assertIsDisplayed()
        rule
            .onNodeWithTag("workout_chart_distance", useUnmergedTree = true)
            .performTouchInput { click(center) }
        rule
            .onNodeWithTag("workout_chart_readout", useUnmergedTree = true)
            .assertTextContains("26:00", substring = true)
    }

    @Test
    fun `zoom buttons narrow the time axis down to five minutes`() {
        rule.setContent {
            StopokhodTheme { WorkoutChart(sampleSession(1).toDetailUi().chart) }
        }

        rule.onNodeWithTag("workout_chart_zoom_out", useUnmergedTree = true).assertIsNotEnabled()
        rule.onNodeWithTag("workout_chart_zoom_in", useUnmergedTree = true).performClick()
        rule.onNodeWithTag("workout_chart_zoom_out", useUnmergedTree = true).assertIsEnabled()
        rule.onNodeWithText("13:00", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("39:00", useUnmergedTree = true).assertIsDisplayed()
        repeat(5) {
            rule.onNodeWithTag("workout_chart_zoom_in", useUnmergedTree = true).performClick()
        }
        rule.onNodeWithTag("workout_chart_zoom_in", useUnmergedTree = true).assertIsNotEnabled()
        rule.onNodeWithText("23:30", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("28:30", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `dragging across the chart moves the cursor`() {
        rule.setContent {
            StopokhodTheme { WorkoutChart(sampleSession(1).toDetailUi().chart) }
        }

        rule
            .onNodeWithTag("workout_chart_distance", useUnmergedTree = true)
            .performTouchInput { swipeLeft() }
        rule
            .onNodeWithTag("workout_chart_readout", useUnmergedTree = true)
            .assertTextContains("00:00", substring = true)
    }
}
