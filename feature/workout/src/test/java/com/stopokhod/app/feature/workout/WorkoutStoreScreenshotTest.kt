package com.stopokhod.app.feature.workout

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.DistanceUnit
import com.stopokhod.app.core.model.MapProjection
import com.stopokhod.app.core.model.MapProvider
import com.stopokhod.app.core.model.RoutePoint
import com.stopokhod.app.core.model.WorkoutKind
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.YearMonth
import java.util.TimeZone

/** RuStore screenshots (9:16) that show workouts, GPS routes and real recorded track shapes. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "ru-w411dp-h731dp-420dpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WorkoutStoreScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private lateinit var previousTimeZone: TimeZone

    @Before
    fun setUp() {
        previousTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(previousTimeZone)
    }

    private fun capture(
        name: String,
        content: @Composable () -> Unit,
    ) {
        rule.setContent {
            StoreThemed(content = content)
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$name.png")
    }

    @Test
    fun `rustore workout plan ru`() =
        capture("rustore_workout_plan_ru") {
            WorkoutScreen(
                state =
                    WorkoutUiState(
                        kind = WorkoutKind.LAPS,
                        lapLengthInput = "400",
                        goalLapsInput = "10",
                        autoLap = true,
                        recordRoute = true,
                        history =
                            StoreWorkoutFixtures
                                .allSessions()
                                .take(3)
                                .map { it.toHistoryUi() }
                                .toImmutableList(),
                        historyTotal = 4,
                        distanceUnit = DistanceUnit.KM,
                    ),
                actions = WorkoutActions(),
                showDebugRoutes = false,
            )
        }

    @Test
    fun `rustore workout active ru`() =
        capture("rustore_workout_active_ru") {
            WorkoutScreen(
                state = WorkoutUiState(active = StoreWorkoutFixtures.activeLapsState()),
                actions = WorkoutActions(),
                showDebugRoutes = false,
            )
        }

    @Test
    fun `rustore workout detail ru`() =
        capture("rustore_workout_detail_ru") {
            WorkoutDetailScreen(
                detail = StoreWorkoutFixtures.walkSession().toDetailUi(routeCorrectionEnabled = false),
                onBack = {},
            )
        }

    @Test
    fun `rustore workout history ru`() =
        capture("rustore_workout_history_ru") {
            WorkoutHistoryScreen(
                state =
                    WorkoutHistoryUi(
                        month = YearMonth.of(2026, 12),
                        days =
                            persistentMapOf(
                                LocalDate.of(2026, 12, 14) to 2,
                                LocalDate.of(2026, 12, 12) to 1,
                                LocalDate.of(2026, 12, 10) to 1,
                                LocalDate.of(2026, 12, 8) to 2,
                                LocalDate.of(2026, 12, 4) to 1,
                            ),
                        selectedDate = LocalDate.of(2026, 12, 14),
                        selectedSessions =
                            persistentListOf(
                                StoreWorkoutFixtures.walkSession().toHistoryUi(routeCorrectionEnabled = false),
                                StoreWorkoutFixtures.loopSession().toHistoryUi(routeCorrectionEnabled = false),
                            ),
                        totalCount = 7,
                        today = LocalDate.of(2026, 12, 16),
                    ),
                distanceUnit = DistanceUnit.KM,
                onBack = {},
            )
        }

    @Test
    fun `rustore route map ru`() {
        val route = StoreWorkoutFixtures.correctedRoute("store_route_walk.gpx")
        val atlas = loadAtlas()
        lateinit var state: MutableState<RouteMapUiState>
        rule.setContent {
            state = remember { mutableStateOf(mapState(route, atlas, 1000, 1400)) }
            StoreThemed {
                RouteMapScreen(
                    state = state.value,
                    onBack = {},
                    actions =
                        RouteMapActions(
                            onSizeChanged = { width, height ->
                                val next = mapState(route, atlas, width, height)
                                if (next.routePoints != state.value.routePoints ||
                                    next.tiles.size != state.value.tiles.size
                                ) {
                                    state.value = next
                                }
                            },
                        ),
                )
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("rustore_route_map_ru.png")
    }

    private fun mapState(
        route: List<RoutePoint>,
        atlas: Bitmap,
        width: Int,
        height: Int,
    ): RouteMapUiState {
        val safeWidth = width.coerceAtLeast(1)
        val safeHeight = height.coerceAtLeast(1)
        val camera = MapProjection.fitRoute(route, safeWidth, safeHeight)
        val viewport = MapProjection.viewport(camera, route, safeWidth, safeHeight)
        val routeLength = MapProjection.routeLengthMeters(route)
        return RouteMapUiState(
            sessionLoaded = true,
            hasRoute = true,
            cameraReady = true,
            tiles =
                viewport.tiles
                    .map { placement ->
                        MapTileUi(
                            tile = placement.tile,
                            leftFraction = placement.leftFraction,
                            topFraction = placement.topFraction,
                            rightFraction = placement.rightFraction,
                            bottomFraction = placement.bottomFraction,
                            bitmap = atlasTile(atlas, placement.tile.x, placement.tile.y),
                        )
                    }.toImmutableList(),
            routePoints =
                viewport.routePoints
                    .map { MapPointUi(it.x, it.y) }
                    .toImmutableList(),
            provider = MapProvider.OPEN_STREET_MAP,
            routeLengthKm = routeLength / 1000f,
            routeLengthMeters = routeLength,
            durationMs = 1_421_000L,
            distanceUnit = DistanceUnit.KM,
            originalRouteAvailable = true,
        )
    }

    private fun loadAtlas(): Bitmap {
        val stream =
            checkNotNull(javaClass.classLoader?.getResourceAsStream("store/store_map_z17.png")) {
                "Missing store map tile atlas"
            }
        return checkNotNull(BitmapFactory.decodeStream(stream)) { "Cannot decode store map atlas" }
    }

    private fun atlasTile(
        atlas: Bitmap,
        x: Int,
        y: Int,
    ): ImageBitmap? {
        val dx = (x - ATLAS_MIN_X) * TILE_SIZE
        val dy = (y - ATLAS_MIN_Y) * TILE_SIZE
        if (dx !in 0..(atlas.width - TILE_SIZE) || dy !in 0..(atlas.height - TILE_SIZE)) {
            return null
        }
        return Bitmap.createBitmap(atlas, dx, dy, TILE_SIZE, TILE_SIZE).asImageBitmap()
    }

    private companion object {
        const val TILE_SIZE = 256
        const val ATLAS_MIN_X = 78705
        const val ATLAS_MIN_Y = 44073
    }
}

@Composable
private fun StoreThemed(content: @Composable () -> Unit) {
    val density = LocalDensity.current.density
    CompositionLocalProvider(LocalDensity provides Density(density, 1f)) {
        StopokhodTheme(darkTheme = false) {
            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                content()
            }
        }
    }
}
