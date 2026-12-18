package com.stopokhod.app.feature.today

import android.content.Context
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.TrackingFailure
import com.stopokhod.app.core.model.TrackingState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** State coverage of the Today screen: steps, progress a11y and every tracking state. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "w411dp-h891dp-xhdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TodayScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var started = 0
    private var stopped = 0
    private var infoOpened = 0
    private var debugOpened = 0
    private var supportOpened = 0
    private var profileOpened = 0
    private var editedSteps: Int? = null

    private fun setState(state: TodayUiState) {
        rule.setContent {
            StopokhodTheme {
                TodayScreen(
                    state = state,
                    onOpenSettings = {},
                    onOpenInfo = { infoOpened++ },
                    onOpenProfile = { profileOpened++ },
                    onOpenDebug = { debugOpened++ },
                    onOpenSupport = { supportOpened++ },
                    onStartTracking = { started++ },
                    onStopTracking = { stopped++ },
                    onSetTodaySteps = { editedSteps = it },
                    onAddSteps = {},
                )
            }
        }
    }

    @Test
    fun `a long hold on the Info icon opens the secret debug screen`() {
        setState(TodayUiState(tracking = TrackingState.Running(StepSourceType.STEP_COUNTER)))

        rule
            .onNodeWithContentDescription(
                context.getString(com.stopokhod.app.core.designsystem.R.string.action_info),
            ).performTouchInput {
                down(center)
                advanceEventTime(DEBUG_LONG_PRESS_HOLD_MS)
                up()
            }

        assertEquals(1, debugOpened)
        assertEquals(0, infoOpened)
    }

    @Test
    fun `a short hold on the Info icon opens Info instead of debug`() {
        setState(TodayUiState(tracking = TrackingState.Running(StepSourceType.STEP_COUNTER)))

        rule
            .onNodeWithContentDescription(
                context.getString(com.stopokhod.app.core.designsystem.R.string.action_info),
            ).performTouchInput {
                down(center)
                advanceEventTime(SHORT_HOLD_MS)
                up()
            }

        assertEquals(0, debugOpened)
        assertEquals(1, infoOpened)
    }

    @Test
    fun `debug recording shows a warning that steps are not counted`() {
        setState(
            TodayUiState(
                tracking = TrackingState.Running(StepSourceType.STEP_COUNTER),
                debugRecording = true,
            ),
        )

        rule.onNodeWithTag("today_debug_warning").assertIsDisplayed()
        rule
            .onNodeWithText(context.getString(R.string.today_debug_recording_title))
            .assertIsDisplayed()
        rule
            .onNodeWithText(context.getString(R.string.today_debug_recording_body))
            .assertIsDisplayed()
    }

    @Test
    fun `no debug warning is shown when recording is off`() {
        setState(TodayUiState(tracking = TrackingState.Running(StepSourceType.STEP_COUNTER)))

        rule.onNodeWithTag("today_debug_warning").assertDoesNotExist()
    }

    @Test
    fun `the support button at the bottom opens the tip link`() {
        setState(TodayUiState(tracking = TrackingState.Running(StepSourceType.STEP_COUNTER)))

        rule
            .onNodeWithTag("today_support")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()

        assertEquals(1, supportOpened)
    }

    @Test
    fun `tapping the progress ring opens the profile to change the goal`() {
        setState(TodayUiState(tracking = TrackingState.Running(StepSourceType.STEP_COUNTER)))

        rule.onNodeWithTag("today_progress").performClick()

        assertEquals(1, profileOpened)
    }

    @Test
    fun `today steps can be edited from the screen with validation`() {
        setState(TodayUiState(steps = 500, tracking = TrackingState.Running(StepSourceType.STEP_COUNTER)))

        rule.onNodeWithTag("today_edit_steps").performClick()
        rule.onNodeWithTag("today_edit_steps_input").performTextReplacement("")
        rule.onNodeWithTag("today_edit_steps_save").assertIsNotEnabled()
        rule.onNodeWithTag("today_edit_steps_input").performTextReplacement("1234")
        rule.onNodeWithTag("today_edit_steps_save").performClick()

        assertEquals(1_234, editedSteps)
    }

    @Test
    fun `cancelling the step edit sends nothing`() {
        setState(TodayUiState(steps = 500, tracking = TrackingState.Running(StepSourceType.STEP_COUNTER)))

        rule.onNodeWithTag("today_edit_steps").performClick()
        rule.onNodeWithTag("today_edit_steps_input").performTextReplacement("900")
        rule.onNodeWithTag("today_edit_steps_cancel").performClick()

        assertEquals(null, editedSteps)
        rule.onNodeWithTag("today_edit_steps_input").assertDoesNotExist()
    }

    @Test
    fun `running state renders steps progress and the stop action`() {
        setState(
            TodayUiState(
                steps = 2_500,
                progress = 0.25f,
                percent = 25,
                distanceKm = 1.88f,
                caloriesKcal = 66,
                tracking = TrackingState.Running(StepSourceType.STEP_COUNTER),
            ),
        )

        rule.onNodeWithTag("today_screen").assertIsDisplayed()
        rule.onNodeWithTag("today_steps", useUnmergedTree = true).assertTextEquals("2,500")
        rule
            .onNodeWithTag("today_progress")
            .assertContentDescriptionEquals(context.getString(R.string.today_progress_a11y, 25))
        rule
            .onNodeWithText(context.getString(com.stopokhod.app.core.designsystem.R.string.action_stop_tracking))
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, stopped)
        assertEquals(0, started)
    }

    @Test
    fun `streak and goal reached are shown`() {
        setState(
            TodayUiState(
                steps = 12_000,
                progress = 1.2f,
                percent = 120,
                goalReached = true,
                streakDays = 3,
                tracking = TrackingState.Running(StepSourceType.STEP_COUNTER),
            ),
        )

        rule.onNodeWithTag("today_goal_reached", useUnmergedTree = true).assertIsDisplayed()
        rule
            .onNodeWithTag("today_streak", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals(context.resources.getQuantityString(R.plurals.today_streak_days, 3, 3))
    }

    @Test
    fun `the history note explains that earlier steps are not recovered`() {
        setState(TodayUiState(tracking = TrackingState.Running(StepSourceType.STEP_COUNTER)))

        rule.onNodeWithTag("today_history_note").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `permission required state explains what to do and offers no toggle`() {
        setState(TodayUiState(tracking = TrackingState.PermissionRequired))

        rule
            .onNodeWithText(
                context.getString(R.string.today_tracking_permission_body),
            ).performScrollTo()
            .assertIsDisplayed()
        rule.onNodeWithTag("tracking_toggle").assertDoesNotExist()
    }

    @Test
    fun `no sensor state is a visible warning`() {
        setState(TodayUiState(tracking = TrackingState.NoSensor))

        rule.onNodeWithText(context.getString(R.string.today_no_sensor)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("tracking_toggle").assertDoesNotExist()
    }

    @Test
    fun `stopped state offers start which reaches the callback`() {
        setState(TodayUiState(tracking = TrackingState.Stopped))

        rule
            .onNodeWithText(
                context.getString(R.string.today_tracking_stopped_body),
            ).performScrollTo()
            .assertIsDisplayed()
        rule.onNodeWithTag("tracking_toggle").performScrollTo().performClick()
        assertEquals(1, started)
    }

    @Test
    fun `failed state offers a retry`() {
        setState(TodayUiState(tracking = TrackingState.Failed(TrackingFailure.START_REJECTED)))

        rule
            .onNodeWithText(context.getString(com.stopokhod.app.core.designsystem.R.string.tracking_failed))
            .performScrollTo()
            .assertIsDisplayed()
        rule.onNodeWithTag("tracking_toggle").performScrollTo().performClick()
        assertEquals(1, started)
    }

    private companion object {
        const val SHORT_HOLD_MS = 600L
        const val DEBUG_LONG_PRESS_HOLD_MS = 2_500L
    }
}
