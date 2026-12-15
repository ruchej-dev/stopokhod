package com.stopokhod.app.feature.workout

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.TrackingFailure
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutLap
import com.stopokhod.app.core.model.WorkoutSample
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** State coverage of the Workout tab and session detail screen. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "w411dp-h891dp-xhdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WorkoutScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var started = 0
    private var paused = 0
    private var resumed = 0
    private var lapped = 0
    private var finished = 0
    private var opened: Long? = null
    private var selectedKind: WorkoutKind? = null
    private var lapLengthInputs = mutableListOf<String>()
    private var autoLapChanges = mutableListOf<Boolean>()
    private var goalInputs = mutableListOf<String>()
    private var recordRouteChanges = mutableListOf<Boolean>()
    private var gpsDistanceChanges = mutableListOf<Boolean>()
    private var locationRequested = 0
    private var locationSettingsOpened = 0
    private var openedRoute: Long? = null
    private val deletedIds = mutableListOf<Long>()
    private var clearedHistory = 0

    private fun actions() =
        WorkoutActions(
            onStart = { started++ },
            onPause = { paused++ },
            onResume = { resumed++ },
            onLap = { lapped++ },
            onFinish = { finished++ },
            onOpenSession = { opened = it },
            onDeleteSession = { deletedIds += it },
            onDeleteAll = { clearedHistory++ },
        )

    private fun planActions() =
        WorkoutPlanActions(
            onKindSelect = { selectedKind = it },
            onLapLengthChange = { lapLengthInputs += it },
            onAutoLapChange = { autoLapChanges += it },
            onGoalLapsChange = { goalInputs += it },
            onRecordRouteChange = { recordRouteChanges += it },
            onUseGpsDistanceChange = { gpsDistanceChanges += it },
        )

    private fun setState(
        state: WorkoutUiState,
        locationGranted: Boolean = true,
    ) {
        rule.setContent {
            StopokhodTheme {
                WorkoutScreen(
                    state = state,
                    actions = actions(),
                    planActions = planActions(),
                    locationGranted = locationGranted,
                    onRequestLocation = { locationRequested++ },
                    onOpenLocationSettings = { locationSettingsOpened++ },
                )
            }
        }
    }

    @Test
    fun `the idle screen shows start options and history`() {
        setState(
            WorkoutUiState(
                history = persistentListOf(sampleSession(1).toHistoryUi()),
            ),
        )

        rule.onNodeWithTag("workout_screen").assertIsDisplayed()
        rule.onNodeWithTag("workout_step_length").assertTextEquals("Step length: 75 cm")
        rule.onNodeWithTag("workout_start_button").performClick()
        assertEquals(1, started)

        rule.onNodeWithTag("workout_screen").performScrollToNode(hasTestTag("workout_history_1"))
        rule.onNodeWithTag("workout_history_1").performClick()
        assertEquals(1L, opened)
    }

    @Test
    fun `clearing the history asks for confirmation before deleting everything`() {
        setState(
            WorkoutUiState(
                history = persistentListOf(sampleSession(1).toHistoryUi()),
            ),
        )

        rule.onNodeWithTag("workout_screen").performScrollToNode(hasTestTag("workout_history_clear"))
        rule.onNodeWithTag("workout_history_clear").performClick()
        rule.onNodeWithTag("workout_history_clear_confirm").performClick()

        assertEquals(1, clearedHistory)
    }

    @Test
    fun `deleting one history item asks for confirmation and reports its id`() {
        setState(
            WorkoutUiState(
                history =
                    persistentListOf(
                        sampleSession(1).toHistoryUi(),
                        sampleSession(2).toHistoryUi(),
                    ),
            ),
        )

        rule.onNodeWithTag("workout_screen").performScrollToNode(hasTestTag("workout_history_delete_2"))
        rule.onNodeWithTag("workout_history_delete_2").performClick()
        rule.onNodeWithTag("workout_delete_confirm").performClick()

        assertEquals(listOf(2L), deletedIds)
    }

    @Test
    fun `the history delete button is hidden while the history is empty`() {
        setState(WorkoutUiState(history = persistentListOf()))

        rule.onNodeWithTag("workout_screen").performScrollToNode(hasTestTag("workout_history_empty"))
        rule.onNodeWithTag("workout_history_clear").assertDoesNotExist()
    }

    @Test
    fun `switching to laps reveals lap length auto lap and goal fields`() {
        setState(WorkoutUiState(kind = WorkoutKind.LAPS, autoLap = true, goalLapsInput = "10"))

        rule.onNodeWithTag("workout_screen").performScrollToNode(hasTestTag("workout_lap_length_input"))
        rule.onNodeWithTag("workout_lap_length_input").performTextReplacement("300")
        rule.onNodeWithTag("workout_screen").performScrollToNode(hasTestTag("workout_auto_lap_switch"))
        rule.onNodeWithTag("workout_auto_lap_switch").performClick()
        rule.onNodeWithTag("workout_screen").performScrollToNode(hasTestTag("workout_goal_laps_input"))
        rule.onNodeWithTag("workout_goal_laps_input").performTextReplacement("7")

        assertEquals("300", lapLengthInputs.first())
        assertEquals(listOf(false), autoLapChanges)
        assertEquals("7", goalInputs.first())
    }

    @Test
    fun `the mode chips report the selected workout kind`() {
        setState(WorkoutUiState(kind = WorkoutKind.FREE))

        rule.onNodeWithTag("workout_screen").performScrollToNode(hasTestTag("workout_mode_laps"))
        rule.onNodeWithTag("workout_mode_laps").performClick()

        assertEquals(WorkoutKind.LAPS, selectedKind)
    }

    @Test
    fun `an invalid plan disables the start button`() {
        setState(
            WorkoutUiState(kind = WorkoutKind.LAPS, lapLengthInput = "10", lapLengthInvalid = true, canStart = false),
        )

        rule.onNodeWithTag("workout_screen").performScrollToNode(hasTestTag("workout_lap_length_error"))
        rule.onNodeWithTag("workout_lap_length_error").assertIsDisplayed()
        rule.onNodeWithTag("workout_start_button").performClick()
        assertEquals(0, started)
    }

    @Test
    fun `route switch reveals the GPS distance switch and reports changes`() {
        setState(WorkoutUiState(recordRoute = true, useGpsDistance = false, kind = WorkoutKind.FREE))

        rule.onNodeWithTag("workout_screen").performScrollToNode(hasTestTag("workout_gps_distance_switch"))
        rule.onNodeWithTag("workout_gps_distance_switch").performClick()
        rule.onNodeWithTag("workout_screen").performScrollToNode(hasTestTag("workout_record_route_switch"))
        rule.onNodeWithTag("workout_record_route_switch").performClick()

        assertEquals(listOf(true), gpsDistanceChanges)
        assertEquals(listOf(false), recordRouteChanges)
    }

    @Test
    fun `missing location permission shows the notice and request buttons`() {
        setState(
            WorkoutUiState(recordRoute = true),
            locationGranted = false,
        )

        rule.onNodeWithTag("workout_screen").performScrollToNode(hasTestTag("workout_location_permission_button"))
        rule.onNodeWithTag("workout_location_permission_button").performClick()
        rule.onNodeWithTag("workout_location_settings_button").performClick()

        assertEquals(1, locationRequested)
        assertEquals(1, locationSettingsOpened)
    }

    @Test
    fun `the detail screen offers the show route button when a route exists`() {
        var routeSession: Long? = null
        val session =
            sampleSession(5).copy(
                route =
                    listOf(
                        com.stopokhod.app.core.model
                            .RoutePoint(55.75, 37.60, 0L),
                        com.stopokhod.app.core.model
                            .RoutePoint(55.76, 37.63, 60_000L),
                    ),
            )
        rule.setContent {
            StopokhodTheme {
                WorkoutDetailScreen(
                    detail = session.toDetailUi(),
                    onBack = {},
                    onOpenRoute = { routeSession = it },
                )
            }
        }

        rule.onNodeWithTag("workout_show_route_button").performClick()

        assertEquals(5L, routeSession)
    }

    @Test
    fun `the detail screen deletes the session after confirmation`() {
        var deleted = 0
        rule.setContent {
            StopokhodTheme {
                WorkoutDetailScreen(
                    detail = sampleSession(5).toDetailUi(),
                    onBack = {},
                    onDelete = { deleted++ },
                )
            }
        }

        rule.onNodeWithTag("workout_detail").performScrollToNode(hasTestTag("workout_detail_delete"))
        rule.onNodeWithTag("workout_detail_delete").performClick()
        rule.onNodeWithTag("workout_detail_delete_confirm").performClick()

        assertEquals(1, deleted)
    }

    @Test
    fun `an active workout shows live metrics and lap controls`() {
        setState(WorkoutUiState(active = active(paused = false, kind = WorkoutKind.FREE)))

        rule.onNodeWithTag("workout_time").assertTextEquals("20:45")
        rule.onNodeWithTag("workout_screen").performScrollToNode(hasTestTag("workout_lap_button"))
        rule.onNodeWithTag("workout_lap_button").performClick()
        // Pause and finish stay pinned at the bottom without scrolling.
        rule.onNodeWithTag("workout_pause_button").assertIsDisplayed().performClick()
        rule.onNodeWithTag("workout_finish_button").assertIsDisplayed()
        assertEquals(1, lapped)
        assertEquals(1, paused)
        assertEquals(0, resumed)
        rule.onNodeWithText("87 m/min").assertDoesNotExist()
    }

    @Test
    fun `a lap workout shows goal progress and the reached badge`() {
        setState(
            WorkoutUiState(
                active = active(paused = false, kind = WorkoutKind.LAPS, goalLaps = 1, goalReached = true),
            ),
        )

        rule.onNodeWithTag("workout_screen").performScrollToNode(hasTestTag("workout_goal_reached"))
        rule.onNodeWithTag("workout_goal_progress").assertIsDisplayed()
        rule.onNodeWithTag("workout_goal_reached").assertIsDisplayed()
    }

    @Test
    fun `finish asks for confirmation before ending the workout`() {
        setState(WorkoutUiState(active = active(paused = true, kind = WorkoutKind.FREE)))

        rule.onNodeWithTag("workout_finish_button").performClick()
        assertEquals(0, finished)
        rule.onNodeWithTag("workout_finish_confirm").performClick()
        assertEquals(1, finished)

        rule.onNodeWithTag("workout_pause_button").performClick()
        assertEquals(1, resumed)
    }

    @Test
    fun `a failed start shows the reason`() {
        setState(WorkoutUiState(failure = TrackingFailure.MISSING_PERMISSION))

        rule.onNodeWithTag("workout_failure").assertIsDisplayed()
        rule
            .onNodeWithText(context.getString(R.string.workout_failed_permission))
            .assertIsDisplayed()
    }

    @Test
    fun `the detail screen switches speed between km per hour and steps per minute`() {
        rule.setContent {
            StopokhodTheme {
                WorkoutDetailScreen(detail = sampleSession(1).toDetailUi(), onBack = {})
            }
        }

        rule.onNodeWithText("4.62 km/h").assertIsDisplayed()
        rule.onNodeWithTag("workout_detail").performScrollToNode(hasTestTag("workout_speed_unit_spm"))
        rule.onNodeWithTag("workout_speed_unit_spm").performClick()

        rule.onNodeWithText("4.62 km/h").assertDoesNotExist()
        rule.onNodeWithText("136 steps/min").assertIsDisplayed()
        rule.onNodeWithTag("workout_speed_unit_spm").assertIsDisplayed()
    }

    @Test
    fun `the detail screen shows the summary chart and laps`() {
        var back = 0
        rule.setContent {
            StopokhodTheme {
                WorkoutDetailScreen(detail = sampleSession(1).toDetailUi(), onBack = { back++ })
            }
        }

        rule.onNodeWithTag("workout_detail").assertIsDisplayed()
        rule.onNodeWithTag("workout_detail_summary").assertIsDisplayed()
        rule
            .onNodeWithContentDescription(context.getString(com.stopokhod.app.core.designsystem.R.string.action_back))
            .performClick()
        assertEquals(1, back)
        rule.onNodeWithTag("workout_detail").performScrollToNode(hasTestTag("workout_chart"))
        rule.onNodeWithTag("workout_chart").assertIsDisplayed()
        rule.onNodeWithTag("workout_detail").performScrollToNode(hasTestTag("workout_laps"))
        rule.onNodeWithTag("workout_laps").assertIsDisplayed()
    }

    @Test
    fun `an empty chart shows the placeholder`() {
        rule.setContent {
            StopokhodTheme { WorkoutChart(WorkoutChartUi()) }
        }

        rule.onNodeWithTag("workout_chart_empty").assertIsDisplayed()
    }

    private fun active(
        paused: Boolean,
        kind: WorkoutKind,
        goalLaps: Int? = null,
        goalReached: Boolean = false,
    ) = ActiveWorkoutUi(
        elapsedMs = 1_245_000L,
        steps = 2_180,
        distanceMeters = 1_635f,
        distanceKm = 1.635f,
        speedKmh = 5.2f,
        cadenceSpm = 116,
        metersPerMinute = 87f,
        maxSpeedKmh = 6.4f,
        paused = paused,
        currentLapIndex = 2,
        currentLapDistanceMeters = 235f,
        currentLapDurationMs = 180_000L,
        laps =
            persistentListOf(
                WorkoutLapUi(1, 240_000L, 5_300, 3_975f, 4.97f),
            ),
        chart =
            buildChart(
                listOf(
                    WorkoutSample(0L, 0f, 0f, 0),
                    WorkoutSample(5_000L, 75f, 4.5f, 100),
                    WorkoutSample(10_000L, 150f, 5.2f, 200),
                ),
            ),
        kind = kind,
        lapLengthMeters = if (kind == WorkoutKind.LAPS) 400f else null,
        autoLap = true,
        goalLaps = goalLaps,
        goalReached = goalReached,
        stepLengthCm = 75f,
        source = StepSourceType.STEP_COUNTER,
    )
}
