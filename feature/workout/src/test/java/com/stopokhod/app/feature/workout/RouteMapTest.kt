package com.stopokhod.app.feature.workout

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.data.DataManagement
import com.stopokhod.app.core.data.MapTileRepository
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.MapProvider
import com.stopokhod.app.core.model.RoutePoint
import com.stopokhod.app.core.model.RouteStop
import com.stopokhod.app.core.model.RouteTransport
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutSession
import com.stopokhod.app.core.workout.WorkoutStateStore
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Route map ViewModel and screen: fit, offline state and missing-route placeholder. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "w411dp-h891dp-xhdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RouteMapTest {
    @get:Rule
    val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val workouts = FakeWorkoutRepository()
    private val settings = FakeWorkoutSettings()
    private val tiles = FakeTiles()
    private val data = FakeRouteDataManagement()
    private val store = WorkoutStateStore()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `the route is fitted and tiles are requested for the visible area`() =
        runTest {
            workouts.sessionsFlow.value = listOf(session(route = sampleRoute()))
            val viewModel = collecting(RouteMapViewModel(workouts, settings, tiles, data))

            viewModel.load(1L)
            viewModel.onSizeChanged(800, 1200)

            val state = viewModel.uiState.value
            assertTrue(state.sessionLoaded)
            assertTrue(state.hasRoute)
            assertTrue(state.cameraReady)
            assertEquals(2, state.routePoints.size)
            assertTrue(state.tiles.isNotEmpty())
            assertTrue(state.offline)
            assertTrue(tiles.requests.isNotEmpty())
            assertEquals(settings.settings.value.mapProvider, tiles.providers.first())
        }

    @Test
    fun `panning and zooming move the projected route`() =
        runTest {
            workouts.sessionsFlow.value = listOf(session(route = sampleRoute()))
            val viewModel = collecting(RouteMapViewModel(workouts, settings, tiles, data))
            viewModel.load(1L)
            viewModel.onSizeChanged(800, 1200)
            val before =
                viewModel.uiState.value.routePoints
                    .map { it.x to it.y }

            viewModel.onPan(-200f, 0f)
            viewModel.onZoom(2f, 0.5f, 0.5f)
            val after =
                viewModel.uiState.value.routePoints
                    .map { it.x to it.y }

            assertTrue(before != after)
            viewModel.onFitRoute()
            assertEquals(before.size, viewModel.uiState.value.routePoints.size)
        }

    @Test
    fun `toggling original route shows raw points without moving the map`() =
        runTest {
            val rawRoute =
                listOf(
                    RoutePoint(55.75, 37.60, 0L, 5f),
                    RoutePoint(55.85, 37.70, 5_000L, 5f),
                    RoutePoint(55.7502, 37.6002, 10_000L, 5f),
                )
            workouts.sessionsFlow.value = listOf(session(route = rawRoute))
            val viewModel = collecting(RouteMapViewModel(workouts, settings, tiles, data))
            viewModel.load(1L)
            viewModel.onSizeChanged(800, 1200)
            val initial = viewModel.uiState.value
            val correctedCount = initial.routePoints.size
            val correctedLength = initial.routeLengthKm
            val tilePlacements = initial.tiles.map { tile -> tile.leftFraction to tile.topFraction }
            assertTrue(initial.originalRouteAvailable)
            assertFalse(initial.showOriginalRoute)

            viewModel.onToggleOriginalRoute()

            val original = viewModel.uiState.value
            assertTrue(original.showOriginalRoute)
            assertEquals(3, original.routePoints.size)
            assertTrue(original.routeLengthKm > correctedLength)
            assertTrue(correctedCount < 3)
            assertEquals(
                "Tiles and camera stay put",
                tilePlacements,
                original.tiles.map {
                    it.leftFraction to
                        it.topFraction
                },
            )
            assertTrue(original.routePoints.any { it.x !in 0f..1f || it.y !in 0f..1f })

            viewModel.onToggleOriginalRoute()

            val corrected = viewModel.uiState.value
            assertFalse(corrected.showOriginalRoute)
            assertEquals(correctedCount, corrected.routePoints.size)
            assertEquals(tilePlacements, corrected.tiles.map { it.leftFraction to it.topFraction })
        }

    @Test
    fun `the camera fits the route when sessions arrive after the first layout pass`() =
        runTest {
            val viewModel = collecting(RouteMapViewModel(workouts, settings, tiles, data))
            viewModel.load(1L)
            viewModel.onSizeChanged(800, 1200)
            assertFalse(viewModel.uiState.value.cameraReady)

            workouts.sessionsFlow.value = listOf(session(route = sampleRoute()))

            val state = viewModel.uiState.value
            assertTrue(state.cameraReady)
            assertTrue(state.routePoints.all { it.x in -1f..2f && it.y in -1f..2f })
            assertTrue(state.routePoints.all { it.x in 0f..1f && it.y in 0f..1f })
        }

    @Test
    fun `provider requiring a key without one shows the key notice and requests no tiles`() =
        runTest {
            workouts.sessionsFlow.value = listOf(session(route = sampleRoute()))
            val darkSettings = FakeWorkoutSettings(UserSettings(mapProvider = MapProvider.CARTO_DARK))
            val viewModel = collecting(RouteMapViewModel(workouts, darkSettings, tiles, data))
            viewModel.load(1L)
            viewModel.onSizeChanged(800, 1200)

            assertTrue(viewModel.uiState.value.missingApiKey)
            assertTrue(tiles.requests.isEmpty())
        }

    @Test
    fun `saving a route passes the name and gpx content to data management`() =
        runTest {
            workouts.sessionsFlow.value = listOf(session(route = sampleRoute()))
            val viewModel = collecting(RouteMapViewModel(workouts, settings, tiles, data))
            viewModel.load(1L)
            viewModel.onSizeChanged(800, 1200)

            viewModel.saveRoute("Morning loop", "content://documents/route.gpx")

            assertEquals("Morning loop", data.savedName)
            assertEquals("Morning loop", viewModel.uiState.value.routeSavedName)
            assertEquals("stopokhod-morning-loop.gpx", viewModel.suggestedRouteFileName("Morning loop"))
        }

    @Test
    fun `stops transport and motion validation are mapped for the route map`() =
        runTest {
            val route = sampleRoute()
            val session =
                session(route = route).copy(
                    stops =
                        listOf(
                            RouteStop(
                                startElapsedMs = 10_000L,
                                endElapsedMs = 190_000L,
                                durationMs = 180_000L,
                                steps = 120,
                                distanceMeters = 60f,
                                latitude = route.first().latitude,
                                longitude = route.first().longitude,
                                radiusMeters = 50f,
                            ),
                        ),
                    routeTransport = RouteTransport.BIKE,
                    routeTransportConfidence = 0.8f,
                    motionValidated = true,
                    motionConfirmedDistanceMeters = 90f,
                    motionUnconfirmedDistanceMeters = 5f,
                )
            workouts.sessionsFlow.value = listOf(session)
            val viewModel = collecting(RouteMapViewModel(workouts, settings, tiles, data))

            viewModel.load(1L)
            viewModel.onSizeChanged(800, 1200)

            val state = viewModel.uiState.value
            assertEquals(1, state.stops.size)
            assertEquals(180_000L, state.stops.single().durationMs)
            assertTrue(state.stops.single().x in 0f..1f)
            assertTrue(state.motionValidated)
            assertEquals(90f, state.motionConfirmedDistanceMeters, 0.001f)
            assertEquals(5f, state.motionUnconfirmedDistanceMeters, 0.001f)
            assertEquals(RouteTransport.BIKE, state.transport)
            assertTrue(state.usesStages)
        }

    @Test
    fun `stops motion notice and stage legend render on the map`() {
        rule.setContent {
            StopokhodTheme {
                RouteMapScreen(
                    state =
                        RouteMapUiState(
                            sessionLoaded = true,
                            hasRoute = true,
                            cameraReady = true,
                            routePoints = persistentListOf(MapPointUi(0.2f, 0.7f), MapPointUi(0.8f, 0.3f)),
                            routeLengthKm = 1.25f,
                            durationMs = 900_000L,
                            usesStages = true,
                            laps = persistentListOf(RouteLapUi(1), RouteLapUi(2)),
                            stops = persistentListOf(RouteStopUi(1, 0.5f, 0.5f, 720_000L)),
                            motionValidated = true,
                            motionConfirmedDistanceMeters = 1000f,
                            motionUnconfirmedDistanceMeters = 25f,
                        ),
                    onBack = {},
                )
            }
        }

        rule.onNodeWithTag("route_map_motion_confirmed").assertIsDisplayed()
        rule.onNodeWithTag("route_map_motion_unconfirmed").assertIsDisplayed()
        rule.onNodeWithTag("route_map_stop_1").assertIsDisplayed()
        rule.onNodeWithText(context.getString(R.string.route_map_stage_label, 1)).assertIsDisplayed()
    }

    @Test
    fun `a missing route is reported instead of a map`() =
        runTest {
            workouts.sessionsFlow.value = listOf(session(route = emptyList()))
            val viewModel = collecting(RouteMapViewModel(workouts, settings, tiles, data))

            viewModel.load(1L)
            viewModel.onSizeChanged(800, 1200)

            assertTrue(viewModel.uiState.value.sessionLoaded)
            assertFalse(viewModel.uiState.value.hasRoute)
        }

    @Test
    fun `the screen renders the route and invokes actions`() {
        var fits = 0
        var backs = 0
        rule.setContent {
            StopokhodTheme {
                RouteMapScreen(
                    state =
                        RouteMapUiState(
                            sessionLoaded = true,
                            hasRoute = true,
                            cameraReady = true,
                            routePoints = persistentListOf(MapPointUi(0.2f, 0.7f), MapPointUi(0.8f, 0.3f)),
                            routeLengthKm = 1.25f,
                            durationMs = 900_000L,
                            offline = true,
                        ),
                    onBack = { backs++ },
                    actions = RouteMapActions(onFitRoute = { fits++ }),
                )
            }
        }

        rule.onNodeWithTag("route_map_canvas").assertIsDisplayed()
        rule.onNodeWithTag("route_map_attribution").assertIsDisplayed()
        rule.onNodeWithTag("route_map_fit_button").performClick()
        rule
            .onNodeWithContentDescription(
                context.getString(com.stopokhod.app.core.designsystem.R.string.action_back),
            ).performClick()
        assertEquals(1, fits)
        assertEquals(1, backs)
    }

    @Test
    fun `loading tiles show a progress indicator on the map`() {
        rule.setContent {
            StopokhodTheme {
                RouteMapScreen(
                    state =
                        RouteMapUiState(
                            sessionLoaded = true,
                            hasRoute = true,
                            cameraReady = true,
                            routePoints = persistentListOf(MapPointUi(0.2f, 0.7f), MapPointUi(0.8f, 0.3f)),
                            routeLengthKm = 1.25f,
                            loadingTiles = true,
                        ),
                    onBack = {},
                )
            }
        }

        rule.onNodeWithTag("route_map_loading").assertIsDisplayed()
        rule.onNodeWithText(context.getString(R.string.route_map_loading)).assertIsDisplayed()
    }

    @Test
    fun `a GPS gap shows the incomplete-route notice`() {
        rule.setContent {
            StopokhodTheme {
                RouteMapScreen(
                    state =
                        RouteMapUiState(
                            sessionLoaded = true,
                            hasRoute = true,
                            cameraReady = true,
                            routePoints = persistentListOf(MapPointUi(0.2f, 0.7f), MapPointUi(0.8f, 0.3f)),
                            routeLengthKm = 12.5f,
                            gapDurationMs = 1_463_000L,
                            durationMs = 2_725_000L,
                        ),
                    onBack = {},
                )
            }
        }

        rule.onNodeWithTag("route_map_gap_notice").assertIsDisplayed()
    }

    @Test
    fun `the original route toggle is shown and reaches the callback`() {
        var toggles = 0
        rule.setContent {
            StopokhodTheme {
                RouteMapScreen(
                    state =
                        RouteMapUiState(
                            sessionLoaded = true,
                            hasRoute = true,
                            cameraReady = true,
                            routeLengthKm = 1.25f,
                            durationMs = 900_000L,
                            originalRouteAvailable = true,
                        ),
                    onBack = {},
                    actions = RouteMapActions(onToggleOriginalRoute = { toggles++ }),
                )
            }
        }

        rule.onNodeWithTag("route_map_original_toggle").assertIsDisplayed().performClick()
        assertEquals(1, toggles)
    }

    @Test
    fun `the original toggle keeps its label and shows the selected state`() {
        rule.setContent {
            StopokhodTheme {
                RouteMapScreen(
                    state =
                        RouteMapUiState(
                            sessionLoaded = true,
                            hasRoute = true,
                            cameraReady = true,
                            routeLengthKm = 12.5f,
                            durationMs = 900_000L,
                            showOriginalRoute = true,
                            originalRouteAvailable = true,
                        ),
                    onBack = {},
                )
            }
        }

        rule.onNodeWithTag("route_map_original_toggle").assertIsDisplayed().assertIsOn()
        rule.onNodeWithText(context.getString(R.string.route_map_original_toggle)).assertIsDisplayed()
        rule.onNodeWithTag("route_map_original_banner").assertDoesNotExist()
    }

    @Test
    fun `the original toggle is off by default`() {
        rule.setContent {
            StopokhodTheme {
                RouteMapScreen(
                    state =
                        RouteMapUiState(
                            sessionLoaded = true,
                            hasRoute = true,
                            cameraReady = true,
                            originalRouteAvailable = true,
                        ),
                    onBack = {},
                )
            }
        }

        rule.onNodeWithTag("route_map_original_toggle").assertIsOff()
    }

    @Test
    fun `the export bar offers gpx and kml actions`() {
        var savedGpx: String? = null
        var savedKml: String? = null
        rule.setContent {
            StopokhodTheme {
                RouteMapScreen(
                    state =
                        RouteMapUiState(
                            sessionLoaded = true,
                            hasRoute = true,
                            cameraReady = true,
                            routeLengthKm = 1.25f,
                            durationMs = 900_000L,
                        ),
                    onBack = {},
                    actions =
                        RouteMapActions(
                            onSaveRoute = { savedGpx = it },
                            onSaveKml = { savedKml = it },
                        ),
                )
            }
        }

        rule.onNodeWithTag("route_map_save_button").assertIsDisplayed()
        rule.onNodeWithTag("route_map_save_kml_button").assertIsDisplayed()
        assertNull(savedGpx)
        assertNull(savedKml)
    }

    @Test
    fun `saving a kml passes the name and file name`() =
        runTest {
            workouts.sessionsFlow.value = listOf(session(route = sampleRoute()))
            val viewModel = collecting(RouteMapViewModel(workouts, settings, tiles, data))
            viewModel.load(1L)
            viewModel.onSizeChanged(800, 1200)

            viewModel.saveKml("Morning loop", "content://documents/route.kml")

            assertEquals("Morning loop", data.savedKmlName)
            assertEquals("Morning loop", viewModel.uiState.value.routeSavedName)
            assertEquals("stopokhod-morning-loop.kml", viewModel.suggestedKmlFileName("Morning loop"))
        }

    @Test
    fun `the screen shows a placeholder when the session has no route`() {
        rule.setContent {
            StopokhodTheme {
                RouteMapScreen(
                    state = RouteMapUiState(sessionLoaded = true, hasRoute = false),
                    onBack = {},
                )
            }
        }

        rule.onNodeWithTag("route_map_missing").assertIsDisplayed()
    }

    private fun TestScope.collecting(viewModel: RouteMapViewModel): RouteMapViewModel {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }

    private fun session(route: List<RoutePoint>) =
        WorkoutSession(
            id = 1L,
            startedAtEpochMs = 1_714_000_000_000L,
            endedAtEpochMs = 1_714_000_900_000L,
            activeDurationMs = 900_000L,
            steps = 1_000,
            distanceMeters = 750f,
            averageSpeedKmh = 3f,
            maxSpeedKmh = 4f,
            stepLengthCm = 75f,
            source = StepSourceType.STEP_COUNTER,
            kind = WorkoutKind.FREE,
            route = route,
            laps = emptyList(),
            samples = emptyList(),
        )

    private fun sampleRoute() =
        listOf(
            RoutePoint(55.75, 37.60, 0L, 5f),
            RoutePoint(55.7503, 37.6005, 60_000L, 5f),
        )

    private class FakeRouteDataManagement : DataManagement {
        var savedName: String? = null
        var savedKmlName: String? = null

        override fun suggestedExportFileName(): String = "history.csv"

        override suspend fun exportHistoryCsv(documentUri: String): Result<Int> = Result.success(0)

        override suspend fun exportRouteGpx(
            documentUri: String,
            name: String,
            route: List<RoutePoint>,
            startedAtEpochMs: Long,
            stops: List<com.stopokhod.app.core.model.RouteStop>,
        ): Result<Unit> {
            savedName = name
            return Result.success(Unit)
        }

        override suspend fun exportRouteKml(
            documentUri: String,
            name: String,
            route: List<RoutePoint>,
            startedAtEpochMs: Long,
            stops: List<com.stopokhod.app.core.model.RouteStop>,
        ): Result<Unit> {
            savedKmlName = name
            return Result.success(Unit)
        }

        override suspend fun readHistoryCsv(documentUri: String): Result<List<com.stopokhod.app.core.model.StepDay>> =
            Result.success(emptyList())

        override suspend fun deleteAllData(): Result<Unit> = Result.success(Unit)
    }

    private class FakeTiles : MapTileRepository {
        val requests = mutableListOf<String>()
        val providers = mutableListOf<MapProvider>()

        override suspend fun tile(
            provider: MapProvider,
            zoom: Int,
            x: Int,
            y: Int,
        ): Result<ByteArray> {
            providers += provider
            requests += "$zoom/$x/$y"
            return Result.failure(IllegalStateException("offline"))
        }

        override suspend fun clearCache() = Unit
    }
}
