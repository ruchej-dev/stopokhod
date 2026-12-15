package com.stopokhod.app.feature.info

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.StepDebugEvent
import com.stopokhod.app.core.model.StepDebugEventKind
import com.stopokhod.app.core.model.TrackingState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** State coverage of the secret debug screen: switch, report, export and clear. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "w411dp-h891dp-xhdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DebugScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var switches = mutableListOf<Boolean>()
    private var exports = 0
    private var clears = 0

    private fun setState(state: DebugUiState) {
        rule.setContent {
            StopokhodTheme {
                DebugScreen(
                    state = state,
                    onBack = {},
                    onEnabledChange = { switches += it },
                    onExportCsv = { exports++ },
                    onClearReport = { clears++ },
                )
            }
        }
    }

    @Test
    fun `debug switch reflects the state and reaches the callback`() {
        setState(DebugUiState(loaded = true, enabled = false))

        rule.onNodeWithTag("debug_screen").assertIsDisplayed()
        rule.onNodeWithTag("debug_toggle").performScrollTo().performClick()

        assertEquals(listOf(true), switches)
    }

    @Test
    fun `summary and recent events are shown`() {
        setState(
            DebugUiState(
                loaded = true,
                enabled = true,
                eventsCount = 2,
                stepsAdded = 65,
                stationarySteps = 65,
                motionEvents = 1,
                rawStart = 100f,
                rawLast = 165f,
                todaySteps = 65,
                tracking = TrackingState.Running(com.stopokhod.app.core.model.StepSourceType.STEP_COUNTER),
                events =
                    listOf(
                        StepDebugEvent(1_000L, StepDebugEventKind.RAW_COUNTER, 165f, 65, 65, 0.04f),
                        StepDebugEvent(2_000L, StepDebugEventKind.MOTION, null, 0, 65, 0.11f),
                    ),
            ),
        )

        rule.onNodeWithTag("debug_summary").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("debug_events").performScrollTo().assertIsDisplayed()
        rule
            .onNodeWithText(context.getString(R.string.debug_event_motion, "0.11 m/s²"))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `export and clear reach their callbacks and clear asks for confirmation`() {
        setState(DebugUiState(loaded = true, enabled = true, eventsCount = 3, stepsAdded = 5))

        rule.onNodeWithTag("debug_export").performScrollTo().performClick()
        assertEquals(1, exports)

        rule.onNodeWithTag("debug_clear").performScrollTo().performClick()
        assertEquals(0, clears)
        rule.onNodeWithTag("debug_clear_confirm").performClick()
        assertEquals(1, clears)
    }

    @Test
    fun `cancelling the clear confirmation keeps the report`() {
        setState(DebugUiState(loaded = true, enabled = true, eventsCount = 3))

        rule.onNodeWithTag("debug_clear").performScrollTo().performClick()
        rule.onNodeWithTag("debug_clear_cancel").performClick()

        assertEquals(0, clears)
        rule.onNodeWithTag("debug_clear_confirm").assertDoesNotExist()
    }

    @Test
    fun `export is disabled when there is nothing to export`() {
        setState(DebugUiState(loaded = true, enabled = false))

        rule.onNodeWithTag("debug_export").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithTag("debug_events_empty").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `recording without tracking explains why no events arrive`() {
        setState(DebugUiState(loaded = true, enabled = true, tracking = TrackingState.Stopped))

        rule
            .onNodeWithText(context.getString(R.string.debug_tracking_required))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `export outcome messages are visible`() {
        setState(
            DebugUiState(
                loaded = true,
                enabled = false,
                eventsCount = 4,
                action = DebugActionState(exportedEvents = 4),
            ),
        )

        rule
            .onNodeWithText(context.getString(R.string.debug_export_success, 4))
            .performScrollTo()
            .assertIsDisplayed()
    }
}
