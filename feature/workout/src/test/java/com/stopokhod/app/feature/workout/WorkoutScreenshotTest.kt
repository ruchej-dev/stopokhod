package com.stopokhod.app.feature.workout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.WorkoutKind
import kotlinx.collections.immutable.persistentListOf
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/** Reference screenshots: en/ru × light/dark × font scale 100/200% (docs/AGENTS.md §4 rule 20). */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "en-w411dp-h891dp-xhdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WorkoutScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private lateinit var previousTimeZone: TimeZone

    @Before
    fun setUp() {
        // Session dates are formatted in the system zone; pin it so goldens match on CI.
        previousTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(previousTimeZone)
    }

    private val historyState =
        WorkoutUiState(
            history = persistentListOf(sampleSession(1).toHistoryUi(), sampleSession(2).toHistoryUi()),
        )

    private val activeState =
        WorkoutUiState(
            active =
                ActiveWorkoutUi(
                    elapsedMs = 1_245_000L,
                    steps = 2_180,
                    distanceMeters = 635f,
                    distanceKm = 0.635f,
                    speedKmh = 5.2f,
                    cadenceSpm = 116,
                    metersPerMinute = 87f,
                    maxSpeedKmh = 6.4f,
                    paused = false,
                    currentLapIndex = 2,
                    currentLapDistanceMeters = 235f,
                    currentLapDurationMs = 180_000L,
                    laps =
                        persistentListOf(
                            WorkoutLapUi(1, 240_000L, 534, 400f, 6.0f),
                        ),
                    chart = buildChart(sampleSession(1).samples),
                    kind = com.stopokhod.app.core.model.WorkoutKind.LAPS,
                    lapLengthMeters = 400f,
                    autoLap = true,
                    goalLaps = 10,
                    goalReached = false,
                    stepLengthCm = 75f,
                    source = com.stopokhod.app.core.model.StepSourceType.STEP_COUNTER,
                ),
        )

    private fun capture(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        rule.setContent {
            WorkoutThemed(dark = dark, fontScale = fontScale, content = content)
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$name.png")
    }

    private fun captureWorkout(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) = capture(name, dark, fontScale) {
        WorkoutScreen(state = historyState, actions = WorkoutActions())
    }

    private fun captureCalibration(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) = capture(name, dark, fontScale) {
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

    @Test
    fun `workout en light font 100`() = captureWorkout("workout_en_light_100")

    @Test
    fun `workout en light font 200`() = captureWorkout("workout_en_light_200", fontScale = 2f)

    @Test
    fun `workout en dark font 100`() = captureWorkout("workout_en_dark_100", dark = true)

    @Test
    fun `workout en dark font 200`() = captureWorkout("workout_en_dark_200", dark = true, fontScale = 2f)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `workout ru light font 100`() = captureWorkout("workout_ru_light_100")

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `workout ru light font 200`() = captureWorkout("workout_ru_light_200", fontScale = 2f)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `workout ru dark font 100`() = captureWorkout("workout_ru_dark_100", dark = true)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `workout ru dark font 200`() = captureWorkout("workout_ru_dark_200", dark = true, fontScale = 2f)

    @Test
    fun `workout laps plan en light font 100`() =
        capture("workout_laps_plan_en_light_100") {
            WorkoutScreen(
                state = WorkoutUiState(kind = WorkoutKind.LAPS, autoLap = true, goalLapsInput = "10"),
                actions = WorkoutActions(),
            )
        }

    @Test
    fun `workout active en light font 100`() =
        capture("workout_active_en_light_100") {
            WorkoutScreen(state = activeState, actions = WorkoutActions())
        }

    @Test
    fun `workout detail en light font 100`() =
        capture("workout_detail_en_light_100") {
            WorkoutDetailScreen(detail = sampleSession(1).toDetailUi(), onBack = {})
        }

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `workout route plan ru light font 200`() =
        capture("workout_route_plan_ru_light_200", fontScale = 2f) {
            WorkoutScreen(
                state =
                    WorkoutUiState(
                        kind = WorkoutKind.FREE,
                        recordRoute = true,
                        useGpsDistance = true,
                    ),
                actions = WorkoutActions(),
                locationGranted = true,
            )
        }

    @Test
    fun `route map en light font 100`() =
        capture("route_map_en_light_100") {
            RouteMapScreen(
                state =
                    RouteMapUiState(
                        sessionLoaded = true,
                        hasRoute = true,
                        cameraReady = true,
                        routePoints =
                            persistentListOf(
                                com.stopokhod.app.feature.workout
                                    .MapPointUi(0.2f, 0.7f),
                                com.stopokhod.app.feature.workout
                                    .MapPointUi(0.35f, 0.55f),
                                com.stopokhod.app.feature.workout
                                    .MapPointUi(0.5f, 0.6f),
                                com.stopokhod.app.feature.workout
                                    .MapPointUi(0.65f, 0.4f),
                                com.stopokhod.app.feature.workout
                                    .MapPointUi(0.8f, 0.3f),
                            ),
                        routeLengthKm = 1.25f,
                        durationMs = 900_000L,
                        offline = true,
                    ),
                onBack = {},
            )
        }

    @Test
    fun `calibration en light font 100`() = captureCalibration("calibration_en_light_100")

    @Test
    fun `calibration en light font 200`() = captureCalibration("calibration_en_light_200", fontScale = 2f)

    @Test
    fun `calibration en dark font 100`() = captureCalibration("calibration_en_dark_100", dark = true)

    @Test
    fun `calibration en dark font 200`() = captureCalibration("calibration_en_dark_200", dark = true, fontScale = 2f)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `calibration ru light font 100`() = captureCalibration("calibration_ru_light_100")

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `calibration ru light font 200`() = captureCalibration("calibration_ru_light_200", fontScale = 2f)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `calibration ru dark font 100`() = captureCalibration("calibration_ru_dark_100", dark = true)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `calibration ru dark font 200`() = captureCalibration("calibration_ru_dark_200", dark = true, fontScale = 2f)
}

@Composable
private fun WorkoutThemed(
    dark: Boolean,
    fontScale: Float,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current.density
    CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
        StopokhodTheme(darkTheme = dark, content = content)
    }
}
