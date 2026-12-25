package com.stopokhod.app.feature.workout

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.core.data.MapTileRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.MapCamera
import com.stopokhod.app.core.model.MapProjection
import com.stopokhod.app.core.model.MapTileRef
import com.stopokhod.app.core.model.RoutePoint
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutState
import com.stopokhod.app.core.workout.WorkoutStateStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

private data class LiveTileKey(
    val provider: com.stopokhod.app.core.model.MapProvider,
    val ref: MapTileRef,
)

/**
 * Map of the workout that is running right now. It observes the live route from
 * [WorkoutStateStore] and uses the same shared disk/memory tile cache as the saved-route map;
 * tile loading happens in the ViewModel scope and never blocks the tracking service.
 */
@HiltViewModel
class LiveRouteMapViewModel
    @Inject
    constructor(
        store: WorkoutStateStore,
        private val settings: SettingsRepository,
        private val tiles: MapTileRepository,
    ) : ViewModel() {
        private data class LocalState(
            val camera: MapCamera? = null,
            val widthPx: Int = 0,
            val heightPx: Int = 0,
            val bitmaps: Map<LiveTileKey, ImageBitmap> = emptyMap(),
            val requested: Set<LiveTileKey> = emptySet(),
            val failed: Set<LiveTileKey> = emptySet(),
            val hiddenLaps: Set<Int> = emptySet(),
        )

        private val local = MutableStateFlow(LocalState())
        private val active: Flow<WorkoutState.Active?> =
            store.workout.map { it as? WorkoutState.Active }.distinctUntilChanged()
        private val route: Flow<List<RoutePoint>> =
            active.map { it?.route.orEmpty() }.distinctUntilChanged()
        private var latestRoute: List<RoutePoint> = emptyList()

        val uiState: StateFlow<RouteMapUiState> =
            combine(active, route, settings.settings, local) { workout, points, userSettings, state ->
                buildUiState(workout, points, userSettings, state)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), RouteMapUiState())

        init {
            viewModelScope.launch {
                route.collect { points ->
                    latestRoute = points
                    ensureCamera(points)
                    refreshTiles(points)
                }
            }
            viewModelScope.launch {
                settings.settings
                    .map { it.mapProvider to (it.cartoApiKey.ifBlank { it.googleApiKey }) }
                    .distinctUntilChanged()
                    .collect {
                        local.update { state ->
                            state.copy(bitmaps = emptyMap(), requested = emptySet(), failed = emptySet())
                        }
                        ensureCamera(latestRoute)
                        refreshTiles(latestRoute)
                    }
            }
        }

        fun onSizeChanged(
            widthPx: Int,
            heightPx: Int,
        ) {
            if (widthPx <= 0 || heightPx <= 0) return
            if (local.value.widthPx == widthPx && local.value.heightPx == heightPx) return
            local.update { it.copy(widthPx = widthPx, heightPx = heightPx) }
            ensureCamera(latestRoute)
            refreshTiles(latestRoute)
        }

        fun onPan(
            dxPx: Float,
            dyPx: Float,
        ) {
            val camera = local.value.camera ?: return
            local.update { it.copy(camera = MapProjection.panCamera(camera, dxPx, dyPx)) }
            refreshTiles(latestRoute)
        }

        fun onZoom(
            factor: Float,
            focusXFraction: Float,
            focusYFraction: Float,
        ) {
            val state = local.value
            val camera = state.camera ?: return
            val zoomed =
                MapProjection
                    .zoomCamera(
                        camera = camera,
                        factor = factor,
                        focusXFraction = focusXFraction,
                        focusYFraction = focusYFraction,
                        widthPx = state.widthPx,
                        heightPx = state.heightPx,
                    ).let { clampZoom(it) }
            local.update { it.copy(camera = zoomed) }
            refreshTiles(latestRoute)
        }

        fun onZoomIn() = onZoom(ZOOM_STEP, 0.5f, 0.5f)

        fun onZoomOut() = onZoom(1f / ZOOM_STEP, 0.5f, 0.5f)

        fun onFitRoute() {
            val points = latestRoute
            val state = local.value
            if (points.size < 2 || state.widthPx <= 0 || state.heightPx <= 0) return
            val camera =
                clampZoom(MapProjection.fitRoute(points, state.widthPx, state.heightPx))
            local.update { it.copy(camera = camera, failed = emptySet()) }
            refreshTiles(points)
        }

        fun onRetryTiles() {
            local.update { it.copy(failed = emptySet()) }
            refreshTiles(latestRoute)
        }

        fun onToggleLap(index: Int) {
            local.update { state ->
                val hidden = if (index in state.hiddenLaps) state.hiddenLaps - index else state.hiddenLaps + index
                state.copy(hiddenLaps = hidden)
            }
        }

        @Suppress("ComplexCondition")
        private fun ensureCamera(points: List<RoutePoint>) {
            val state = local.value
            if (state.camera != null || points.size < 2 || state.widthPx <= 0 || state.heightPx <= 0) return
            val camera = MapProjection.fitRoute(points, state.widthPx, state.heightPx)
            local.update { it.copy(camera = clampZoom(camera)) }
        }

        @Suppress("ComplexCondition", "ReturnCount")
        private fun refreshTiles(points: List<RoutePoint>) {
            val state = local.value
            val camera = state.camera ?: return
            if (state.widthPx <= 0 || state.heightPx <= 0) return
            if (points.isEmpty()) return
            val userSettings = settings.settings.value
            val provider = userSettings.mapProvider
            if (provider.requiresApiKey && apiKeyFor(userSettings).isBlank()) return
            val placements = MapProjection.viewport(camera, points, state.widthPx, state.heightPx).tiles
            val keys =
                placements
                    .map { LiveTileKey(provider, it.tile) }
                    .distinct()
                    .filter { it !in state.bitmaps && it !in state.requested && it !in state.failed }
            if (keys.isEmpty()) return
            local.update { it.copy(requested = it.requested + keys) }
            keys.forEach(::loadTile)
        }

        private fun loadTile(key: LiveTileKey) {
            viewModelScope.launch {
                val bytes = tiles.tile(key.provider, key.ref.zoom, key.ref.x, key.ref.y).getOrNull()
                val bitmap =
                    bytes?.let { data ->
                        withContext(Dispatchers.Default) {
                            BitmapFactory.decodeByteArray(data, 0, data.size)?.asImageBitmap()
                        }
                    }
                local.update { current ->
                    current.copy(
                        bitmaps = if (bitmap != null) current.bitmaps + (key to bitmap) else current.bitmaps,
                        requested = current.requested - key,
                        failed = if (bitmap == null) current.failed + key else current.failed,
                    )
                }
            }
        }

        private fun clampZoom(camera: MapCamera): MapCamera =
            camera.copy(zoom = camera.zoom.coerceAtMost(settings.settings.value.mapProvider.maxZoom))

        @Suppress("LongMethod")
        private fun buildUiState(
            workout: WorkoutState.Active?,
            points: List<RoutePoint>,
            userSettings: com.stopokhod.app.core.model.UserSettings,
            state: LocalState,
        ): RouteMapUiState {
            val mapProvider = userSettings.mapProvider
            val missingApiKey = mapProvider.requiresApiKey && apiKeyFor(userSettings).isBlank()
            val viewport =
                state.camera?.let { camera ->
                    if (state.widthPx > 0 && state.heightPx > 0) {
                        MapProjection.viewport(camera, points, state.widthPx, state.heightPx)
                    } else {
                        null
                    }
                }
            val tilesUi =
                viewport
                    ?.tiles
                    .orEmpty()
                    .map { placement ->
                        MapTileUi(
                            tile = placement.tile,
                            leftFraction = placement.leftFraction,
                            topFraction = placement.topFraction,
                            rightFraction = placement.rightFraction,
                            bottomFraction = placement.bottomFraction,
                            bitmap = state.bitmaps[LiveTileKey(mapProvider, placement.tile)],
                        )
                    }.toImmutableList()
            val offline =
                state.requested.isEmpty() &&
                    !missingApiKey &&
                    tilesUi.isNotEmpty() &&
                    tilesUi.all { it.bitmap == null }
            val laps = workout?.laps.orEmpty()
            val routePoints =
                viewport
                    ?.routePoints
                    .orEmpty()
                    .mapIndexed { index, point ->
                        MapPointUi(
                            x = point.x,
                            y = point.y,
                            lapIndex = lapIndexAt(points.getOrNull(index)?.elapsedMs ?: 0L, laps),
                            startsNewSegment = point.startsNewSegment,
                        )
                    }.toImmutableList()
            return RouteMapUiState(
                sessionLoaded = workout != null,
                hasRoute = points.size > 1,
                cameraReady = state.camera != null,
                tiles = tilesUi,
                routePoints = routePoints,
                provider = mapProvider,
                routeLengthMeters = MapProjection.routeLengthMeters(points),
                durationMs = workout?.elapsedMs ?: 0L,
                distanceUnit = userSettings.distanceUnit,
                loadingTiles = state.requested.isNotEmpty(),
                offline = offline,
                missingApiKey = missingApiKey,
                laps =
                    if (laps.size > 1) {
                        laps.map { RouteLapUi(it.index) }.toImmutableList()
                    } else {
                        persistentListOf()
                    },
                hiddenLaps = state.hiddenLaps,
                usesStages = workout?.kind == WorkoutKind.FREE,
                originalRouteAvailable = false,
            )
        }

        private fun apiKeyFor(userSettings: com.stopokhod.app.core.model.UserSettings): String =
            when (userSettings.mapProvider) {
                com.stopokhod.app.core.model.MapProvider.GOOGLE_MAPS -> userSettings.googleApiKey
                else -> userSettings.cartoApiKey
            }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
            const val ZOOM_STEP = 2f
        }
    }
