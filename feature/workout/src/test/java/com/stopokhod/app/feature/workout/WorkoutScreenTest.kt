package com.stopokhod.app.feature.workout

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.DistanceUnit
import com.stopokhod.app.core.model.RouteStop
import com.stopokhod.app.core.model.RouteTransport
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.TrackingFailure
import com.stopokhod.app.core.model.WorkoutAdvisory
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutLap
import com.stopokhod.app.core.model.WorkoutSample
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.YearMonth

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
    private var measureStarted = 0
    private var measurePaused = 0
    private var measureResumed = 0
    private var measureFinished = 0
    private var measureCancelled = 0
    private var measureApplied = 0
    private var measureDiscarded = 0
    private var historyOpened = 0

    private fun actions() =
        WorkoutActions(
            onStart = { started++ },
            onPause = { paused++ },
            onResume = { resumed++ },
            onLap = { lapped++ },
            onFinish = { finished++ },
            onOpenSession = { opened = it },
            onOpenHistory = { historyOpened++ },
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

    private fun measureActions() =
        LapMeasureActions(
            onStart = { measureStarted++ },
            onPause = { measurePaused++ },
            onResume = { measureResumed++ },
            onFinish = { measureFinished++ },
            onCancel = { measureCancelled++ },
            onApply = { measureApplied++ },
            onDiscard = { measureDiscarded++ },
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
                    measureActions = measureActions(),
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
        rule.onNodeWithTag("workout_start_button").performClick()
        assertEquals(1, started)

        rule.onNodeWithTag("workout_screen").performScrollToNode(hasTestTag("workout_history_1"))
        rule.onNodeWithTag("workout_history_route_1", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("workout_history_1").performClick()
        assertEquals(1L, opened)
    }

    @Test
    fun `history cards and the header expose no quick delete actions`() {
        setState(
            WorkoutUiState(
                history = persistentListOf(sampleSession(1).toHistoryUi()),
            ),
        )

        rule.onNodeWithTag("workout_history_clear").assertDoesNotExist()
        rule.onNodeWithTag("workout_history_delete_1").assertDoesNotExist()
        rule.onNodeWithTag("workout_screen").performScrollToNode(hasTestTag("workout_history_1"))
        rule.onNodeWithTag("workout_history_1").assertIsDisplayed()
    }

    @Test
    fun `a vehicle-suspected history card shows the car icon`() {
        val base = sampleSession(1).toHistoryUi()
        setState(
            WorkoutUiState(
                history =
                    persistentListOf(
                        base.copy(summary = base.summary.copy(vehicleSuspected = true)),
                    ),
            ),
        )

        rule.onNodeWithTag("workout_screen").performScrollToNode(hasTestTag("workout_history_1"))
        rule.onNodeWithTag("workout_history_vehicle_1", useUnmergedTree = true).assertExists()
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
                            .RoutePoint(55.75, 37.60, 0L, 5f),
                        com.stopokhod.app.core.model
                            .RoutePoint(55.7503, 37.6005, 60_000L, 5f),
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
    fun `the detail screen moves the session to trash only from its overflow menu`() {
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

        rule.onNodeWithTag("workout_detail_delete").assertDoesNotExist()
        rule.onNodeWithTag("workout_detail_menu").performClick()
        assertEquals(0, deleted)
        rule.onNodeWithTag("workout_detail_trash").performClick()
        rule.onNodeWithTag("workout_detail_trash_confirm").performClick()

        assertEquals(1, deleted)
    }

    @Test
    fun `the laps plan offers lap measurement from the plan card`() {
        setState(WorkoutUiState(kind = WorkoutKind.LAPS, autoLap = true, goalLapsInput = "10"))

        rule.onNodeWithTag("workout_screen").performScrollToNode(hasTestTag("workout_measure_lap_button"))
        rule.onNodeWithTag("workout_measure_lap_button").performClick()

        assertEquals(1, measureStarted)
    }

    @Test
    fun `an active lap measurement shows distance pause and finish controls`() {
        setState(
            WorkoutUiState(
                kind = WorkoutKind.LAPS,
                measure =
                    LapMeasureUi(
                        active = true,
                        paused = false,
                        elapsedMs = 185_000L,
                        distanceMeters = 384.6f,
                        speedKmh = 5.2f,
                        pointCount = 42,
                    ),
            ),
        )

        rule.onNodeWithTag("workout_measure_card").assertIsDisplayed()
        rule.onNodeWithTag("workout_measure_time").assertTextEquals("03:05")
        rule.onNodeWithText("GPS points").assertIsDisplayed()
        rule.onNodeWithTag("workout_measure_finish_button").assertIsDisplayed()
        rule.onNodeWithTag("workout_measure_pause_button").performClick()
        rule.onNodeWithTag("workout_measure_finish_button").performClick()
        rule.onNodeWithTag("workout_measure_cancel_button").performClick()
        assertEquals(0, measureCancelled)
        rule.onNodeWithTag("workout_measure_cancel_confirm").performClick()

        assertEquals(1, measurePaused)
        assertEquals(1, measureFinished)
        assertEquals(1, measureCancelled)
    }

    @Test
    fun `a paused lap measurement offers resume and shows the paused badge`() {
        setState(
            WorkoutUiState(
                kind = WorkoutKind.LAPS,
                measure =
                    LapMeasureUi(
                        active = true,
                        paused = true,
                        elapsedMs = 60_000L,
                        distanceMeters = 120f,
                        pointCount = 12,
                    ),
            ),
        )

        rule.onNodeWithTag("workout_measure_paused").assertIsDisplayed()
        rule.onNodeWithTag("workout_measure_pause_button").performClick()

        assertEquals(1, measureResumed)
        assertEquals(0, measurePaused)
    }

    @Test
    fun `a finished measurement applies or discards the corrected lap length`() {
        setState(
            WorkoutUiState(
                kind = WorkoutKind.LAPS,
                lapLengthInput = "400",
                measure =
                    LapMeasureUi(
                        resultDistanceMeters = 384.6f,
                        resultDurationMs = 185_000L,
                        canApply = true,
                    ),
            ),
        )

        rule.onNodeWithTag("workout_measure_result_dialog").assertIsDisplayed()
        rule.onNodeWithTag("workout_measure_apply").performClick()

        assertEquals(1, measureApplied)
        assertEquals(0, measureDiscarded)
    }

    @Test
    fun `an out-of-range measurement can only be dismissed`() {
        setState(
            WorkoutUiState(
                kind = WorkoutKind.LAPS,
                lapLengthInput = "400",
                measure =
                    LapMeasureUi(
                        resultDistanceMeters = 12f,
                        resultDurationMs = 10_000L,
                        canApply = false,
                    ),
            ),
        )

        rule.onNodeWithTag("workout_measure_out_of_range").assertIsDisplayed()
        rule.onNodeWithTag("workout_measure_apply").performClick()

        assertEquals(0, measureApplied)
        assertEquals(1, measureDiscarded)
    }

    @Test
    fun `a measurement failure is shown with the reason`() {
        setState(
            WorkoutUiState(
                kind = WorkoutKind.LAPS,
                measure = LapMeasureUi(failure = TrackingFailure.MISSING_PERMISSION),
            ),
        )

        rule.onNodeWithTag("workout_measure_failure").assertIsDisplayed()
        rule
            .onNodeWithText(context.getString(R.string.workout_measure_failed_permission))
            .assertIsDisplayed()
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
    fun `swiping the detail screen moves to the next and previous sessions`() {
        var previous = 0
        var next = 0
        var detail by
            mutableStateOf(
                sampleSession(2)
                    .toDetailUi()
                    .copy(hasPrevious = true, hasNext = true),
            )
        rule.setContent {
            StopokhodTheme {
                WorkoutDetailScreen(
                    detail = detail,
                    onBack = {},
                    onPrevious = {
                        previous++
                        detail = detail.copy(id = 3)
                    },
                    onNext = {
                        next++
                        detail = detail.copy(id = 1)
                    },
                )
            }
        }

        rule.onNodeWithTag("workout_detail").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        assertEquals(1, next)
        rule.onNodeWithTag("workout_detail").performTouchInput { swipeRight() }
        rule.waitForIdle()
        assertEquals(1, previous)
    }

    @Test
    fun `swiping the detail screen at the edges does nothing`() {
        var previous = 0
        var next = 0
        rule.setContent {
            StopokhodTheme {
                WorkoutDetailScreen(
                    detail = sampleSession(2).toDetailUi(),
                    onBack = {},
                    onPrevious = { previous++ },
                    onNext = { next++ },
                )
            }
        }

        rule.onNodeWithTag("workout_detail").performTouchInput { swipeLeft() }
        rule.onNodeWithTag("workout_detail").performTouchInput { swipeRight() }

        assertEquals(0, previous)
        assertEquals(0, next)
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
    fun `free workouts call manual marks route segments while laps keep laps`() {
        setState(WorkoutUiState(active = active(paused = false, kind = WorkoutKind.FREE)))

        rule.onNodeWithTag("workout_current_lap").assertIsDisplayed()
        rule.onNodeWithText(context.getString(R.string.workout_current_stage, 2)).assertIsDisplayed()
        rule.onNodeWithTag("workout_lap_button").assertIsDisplayed()
        rule.onNodeWithText(context.getString(R.string.workout_stage_button)).assertIsDisplayed()
    }

    @Test
    fun `a long rest advisory offers pause and reaches the callback`() {
        setState(
            WorkoutUiState(
                active =
                    active(paused = false, kind = WorkoutKind.FREE).copy(
                        advisory = WorkoutAdvisory.REST_OFFER_PAUSE,
                    ),
            ),
        )

        rule.onNodeWithTag("workout_advisory_rest").assertIsDisplayed()
        rule.onNodeWithTag("workout_advisory_pause").performClick()
        assertEquals(1, paused)
    }

    @Test
    fun `silent step sensor advisory is shown without a pause button`() {
        setState(
            WorkoutUiState(
                active =
                    active(paused = false, kind = WorkoutKind.FREE).copy(
                        advisory = WorkoutAdvisory.STEP_SENSOR_SILENT,
                    ),
            ),
        )

        rule.onNodeWithTag("workout_advisory_sensor").assertIsDisplayed()
        rule.onNodeWithTag("workout_advisory_pause").assertDoesNotExist()
        rule.onNodeWithText(context.getString(R.string.workout_sensor_silent_warning)).assertIsDisplayed()
    }

    @Test
    fun `history shows the bicycle icon for a bike route`() {
        val base = sampleSession(1).toHistoryUi()
        setState(
            WorkoutUiState(
                history = persistentListOf(base.copy(summary = base.summary.copy(transport = RouteTransport.BIKE))),
            ),
        )

        rule.onNodeWithTag("workout_screen").performScrollToNode(hasTestTag("workout_history_1"))
        rule.onNodeWithTag("workout_history_bicycle_1", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `detail shows stops motion aggregates and transport`() {
        val session =
            sampleSession(1).copy(
                routeTransport = RouteTransport.BIKE,
                routeTransportConfidence = 0.8f,
                motionValidated = true,
                motionConfirmedDistanceMeters = 500f,
                motionUnconfirmedDistanceMeters = 25f,
                samples =
                    listOf(
                        WorkoutSample(
                            elapsedMs = 5_000L,
                            distanceMeters = 10f,
                            speedKmh = 5f,
                            steps = 10,
                            motionMps2 = 1.1f,
                            peakMotionMps2 = 2.5f,
                            motionPeakCount = 4,
                            lateralPeakMps2 = 0.7f,
                            motionSampleCount = 50,
                        ),
                    ),
                stops =
                    listOf(
                        RouteStop(
                            startElapsedMs = 10_000L,
                            endElapsedMs = 190_000L,
                            durationMs = 180_000L,
                            steps = 120,
                            distanceMeters = 60f,
                            latitude = 55.75,
                            longitude = 37.60,
                            radiusMeters = 50f,
                        ),
                    ),
            )
        rule.setContent {
            StopokhodTheme {
                WorkoutDetailScreen(detail = session.toDetailUi(), onBack = {})
            }
        }

        rule.onNodeWithTag("workout_detail").performScrollToNode(hasTestTag("workout_stops"))
        rule.onNodeWithTag("workout_stops").assertIsDisplayed()
        rule.onNodeWithTag("workout_stop_1").assertExists()
        rule.onNodeWithTag("workout_detail").performScrollToNode(hasTestTag("workout_motion"))
        rule.onNodeWithTag("workout_motion").assertIsDisplayed()
        rule.onAllNodes(hasText("%1\$s", substring = true)).assertCountEquals(0)
        rule.onNodeWithTag("workout_detail_bicycle").assertExists()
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
