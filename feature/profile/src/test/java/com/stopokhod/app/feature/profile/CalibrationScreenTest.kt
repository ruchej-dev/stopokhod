package com.stopokhod.app.feature.profile

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** State coverage of the step length calibration screen. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "w411dp-h891dp-xhdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CalibrationScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var distanceChanges = mutableListOf<String>()
    private var starts = 0
    private var finishes = 0
    private var saves = 0
    private var resets = 0
    private var backs = 0

    private fun setState(state: CalibrationUiState) {
        rule.setContent {
            StopokhodTheme {
                CalibrationScreen(
                    state = state,
                    actions =
                        CalibrationActions(
                            onDistanceChange = { distanceChanges += it },
                            onStartRound = { starts++ },
                            onFinishRound = { finishes++ },
                            onSave = { saves++ },
                            onReset = { resets++ },
                        ),
                    onBack = { backs++ },
                )
            }
        }
    }

    @Test
    fun `the idle screen edits the distance and starts counting`() {
        setState(CalibrationUiState())

        rule
            .onNodeWithTag("calibration_distance_input")
            .performTextReplacement("250")
        rule.onNodeWithTag("calibration_start_button").performClick()

        assertEquals(listOf("250"), distanceChanges)
        assertEquals(1, starts)
        assertEquals(0, finishes)
    }

    @Test
    fun `an invalid distance disables the start button`() {
        setState(CalibrationUiState(distanceInput = "5", distanceInvalid = true))

        rule.onNodeWithTag("calibration_distance_error").assertIsDisplayed()
        rule.onNodeWithTag("calibration_start_button").assertIsNotEnabled()
    }

    @Test
    fun `a running round shows live steps and can be finished`() {
        setState(CalibrationUiState(running = true, runSteps = 64, runElapsedMs = 43_000L))

        rule.onNodeWithTag("calibration_run_steps").assertTextEquals("Steps: 64")
        rule.onNodeWithTag("calibration_finish_button").performClick()

        assertEquals(1, finishes)
    }

    @Test
    fun `two rounds show the summary and save the result`() {
        setState(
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
        )

        rule.onNodeWithTag("calibration_summary").assertIsDisplayed()
        rule.onNodeWithTag("calibration_save_button").performClick()
        assertEquals(1, saves)
    }

    @Test
    fun `reset asks for confirmation before restoring the default`() {
        setState(CalibrationUiState(currentStepLengthCm = 82f, isDefault = false))

        rule.onNodeWithTag("calibration_reset_button").performClick()
        assertEquals(0, resets)
        rule.onNodeWithTag("calibration_reset_confirm").performClick()
        assertEquals(1, resets)
    }

    @Test
    fun `an error message is shown`() {
        setState(CalibrationUiState(error = CalibrationError.NoSteps))

        rule.onNodeWithTag("calibration_error").assertIsDisplayed()
        rule
            .onNodeWithText(context.getString(R.string.calibration_error_no_steps))
            .assertIsDisplayed()
    }
}
