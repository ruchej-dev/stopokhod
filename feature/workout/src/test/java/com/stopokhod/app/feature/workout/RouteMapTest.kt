package com.stopokhod.app.feature.workout

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.data.DataManagement
import com.stopokhod.app.core.data.MapTileRepository
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.MapProvider
import com.stopokhod.app.core.model.RoutePoint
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
            assertTrue(state.googleMapsUrl != null && state.yandexMapsUrl != null)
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
    fun `the sharing bar invokes share copy and external map actions`() {
        var shared: String? = null
        var copied: String? = null
        var opened: String? = null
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
                            googleMapsUrl = "https://www.google.com/maps/dir/?api=1",
                            yandexMapsUrl = "https://yandex.ru/maps/?rtext=1",
                            openStreetMapUrl = "https://www.openstreetmap.org/directions",
                        ),
                    onBack = {},
                    actions =
                        RouteMapActions(
                            onShareRoute = { shared = it },
                            onCopyRoute = { copied = it },
                            onOpenUrl = { opened = it },
                        ),
                )
            }
        }

        rule.onNodeWithTag("route_map_share_button").performClick()
        assertTrue(shared?.contains("https://www.google.com/maps/dir/?api=1") == true)
        rule.onNodeWithTag("route_map_more_button").performClick()
        rule.onNodeWithTag("route_map_copy_button").performClick()
        assertEquals(shared, copied)
        rule.onNodeWithTag("route_map_more_button").performClick()
        rule.onNodeWithTag("route_map_google_button").performClick()
        assertEquals("https://www.google.com/maps/dir/?api=1", opened)
        rule.onNodeWithTag("route_map_save_button").assertIsDisplayed()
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
            RoutePoint(55.76, 37.63, 60_000L, 5f),
        )

    private class FakeRouteDataManagement : DataManagement {
        var savedName: String? = null

        override fun suggestedExportFileName(): String = "history.csv"

        override suspend fun exportHistoryCsv(documentUri: String): Result<Int> = Result.success(0)

        override suspend fun exportRouteGpx(
            documentUri: String,
            name: String,
            route: List<RoutePoint>,
            startedAtEpochMs: Long,
        ): Result<Unit> {
            savedName = name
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
