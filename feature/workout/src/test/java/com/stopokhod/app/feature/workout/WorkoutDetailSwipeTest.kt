package com.stopokhod.app.feature.workout

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Swipe paging on the workout detail screen must not steal horizontal drags on the chart. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "w411dp-h891dp-xhdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WorkoutDetailSwipeTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `swiping across the chart does not turn the workout page`() {
        var previous = 0
        var next = 0
        val detail = sampleSession(1).toDetailUi().copy(hasPrevious = true, hasNext = true)
        rule.setContent {
            StopokhodTheme {
                WorkoutDetailScreen(
                    detail = detail,
                    onBack = {},
                    onPrevious = { previous++ },
                    onNext = { next++ },
                )
            }
        }

        rule.onNodeWithTag("workout_detail").performScrollToNode(hasTestTag("workout_chart"))
        rule
            .onNodeWithTag("workout_chart_distance", useUnmergedTree = true)
            .performTouchInput { swipeLeft() }
        rule.waitForIdle()
        assertEquals(0, next)
        assertEquals(0, previous)

        rule.onNodeWithTag("workout_chart_zoom_in", useUnmergedTree = true).performClick()
        rule
            .onNodeWithTag("workout_chart_distance", useUnmergedTree = true)
            .performTouchInput { swipeLeft() }
        rule.waitForIdle()
        assertEquals(0, next)
        assertEquals(0, previous)

        rule.onNodeWithTag("workout_detail").performScrollToNode(hasTestTag("workout_detail_summary"))
        rule.onNodeWithTag("workout_detail_summary").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        assertEquals(1, next)
    }
}
