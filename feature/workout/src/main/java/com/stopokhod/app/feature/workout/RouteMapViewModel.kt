package com.stopokhod.app.feature.workout

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.core.data.MapTileRepository
import com.stopokhod.app.core.data.WorkoutRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.MapCamera
import com.stopokhod.app.core.model.MapProjection
import com.stopokhod.app.core.model.MapProvider
import com.stopokhod.app.core.model.MapTileRef
import com.stopokhod.app.core.model.WorkoutSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

private data class TileKey(
    val provider: MapProvider,
    val ref: MapTileRef,
)

/**
 * Route map state: fits the recorded route, keeps pan/zoom camera and loads visible map tiles
 * through [MapTileRepository]. Projection math lives in [MapProjection], so this class only
 * updates the camera and triggers tile loading.
 */
@Suppress("TooManyFunctions")
@HiltViewModel
class RouteMapViewModel
    @Inject
    constructor(
        private val workouts: WorkoutRepository,
        private val settings: SettingsRepository,
        private val tiles: MapTileRepository,
    ) : ViewModel() {
        private val local = MutableStateFlow(LocalState())

        val uiState: StateFlow<RouteMapUiState> =
            combine(workouts.sessions, settings.settings, local) { sessions, userSettings, state ->
                buildUiState(sessions, userSettings.mapProvider, state)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), RouteMapUiState())

        init {
            viewModelScope.launch {
                settings.mapProvider.drop(1).collect {
                    local.update { state ->
                        state.copy(bitmaps = emptyMap(), requested = emptySet(), failed = emptySet())
                    }
                    refreshTiles()
                }
            }
        }

        fun load(sessionId: Long) {
            local.update { it.copy(sessionId = sessionId) }
            ensureCamera()
            refreshTiles()
        }

        fun onSizeChanged(
            widthPx: Int,
            heightPx: Int,
        ) {
            if (widthPx <= 0 || heightPx <= 0) return
            val state = local.value
            if (state.widthPx == widthPx && state.heightPx == heightPx) return
            local.update { it.copy(widthPx = widthPx, heightPx = heightPx) }
            ensureCamera()
            refreshTiles()
        }

        fun onPan(
            dxPx: Float,
            dyPx: Float,
        ) {
            val camera = local.value.camera ?: return
            local.update { it.copy(camera = MapProjection.panCamera(camera, dxPx, dyPx)) }
            refreshTiles()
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
                    ).let { clampZoom(it, settings.mapProvider.value) }
            local.update { it.copy(camera = zoomed) }
            refreshTiles()
        }

        fun onZoomIn() = onZoom(ZOOM_STEP, 0.5f, 0.5f)

        fun onZoomOut() = onZoom(1f / ZOOM_STEP, 0.5f, 0.5f)

        fun onFitRoute() {
            val state = local.value
            val route = currentSession()?.route ?: return
            if (route.isEmpty() || state.widthPx <= 0 || state.heightPx <= 0) return
            val camera =
                clampZoom(MapProjection.fitRoute(route, state.widthPx, state.heightPx), settings.mapProvider.value)
            local.update { it.copy(camera = camera) }
            refreshTiles()
        }

        private fun currentSession(): WorkoutSession? =
            workouts.sessions.value.firstOrNull { it.id == local.value.sessionId }

        private fun ensureCamera() {
            val state = local.value
            if (state.camera != null || state.widthPx <= 0 || state.heightPx <= 0) return
            val route = currentSession()?.route.orEmpty()
            val camera =
                if (route.size > 1) {
                    MapProjection.fitRoute(route, state.widthPx, state.heightPx)
                } else {
                    MapCamera(0.5, 0.5, 3.0)
                }
            local.update { it.copy(camera = clampZoom(camera, settings.mapProvider.value)) }
        }

        private fun refreshTiles() {
            val state = local.value
            val camera = state.camera ?: return
            val session = currentSession() ?: return
            if (state.widthPx <= 0 || state.heightPx <= 0 || session.route.isEmpty()) return
            val provider = settings.mapProvider.value
            val placements = MapProjection.viewport(camera, session.route, state.widthPx, state.heightPx).tiles
            val keys =
                placements
                    .map { placement -> TileKey(provider, placement.tile) }
                    .distinct()
                    .filter { key ->
                        !state.bitmaps.containsKey(key) && key !in state.requested && key !in state.failed
                    }
            if (keys.isEmpty()) return
            local.update { it.copy(requested = it.requested + keys) }
            keys.forEach { key ->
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
        }

        private fun clampZoom(
            camera: MapCamera,
            provider: MapProvider,
        ): MapCamera = camera.copy(zoom = camera.zoom.coerceAtMost(provider.maxZoom))

        private fun buildUiState(
            sessions: List<WorkoutSession>,
            provider: MapProvider,
            state: LocalState,
        ): RouteMapUiState {
            val session = sessions.firstOrNull { it.id == state.sessionId }
            val route = session?.route.orEmpty()
            val camera = state.camera
            val viewport =
                if (camera != null && state.widthPx > 0 && state.heightPx > 0) {
                    MapProjection.viewport(camera, route, state.widthPx, state.heightPx)
                } else {
                    null
                }
            val resources = viewport?.tiles.orEmpty()
            val tileUi =
                resources
                    .map { placement ->
                        MapTileUi(
                            tile = placement.tile,
                            leftFraction = placement.leftFraction,
                            topFraction = placement.topFraction,
                            rightFraction = placement.rightFraction,
                            bottomFraction = placement.bottomFraction,
                            bitmap = state.bitmaps[TileKey(provider, placement.tile)],
                        )
                    }.toImmutableList()
            val loading = state.requested.isNotEmpty()
            val offline =
                !loading &&
                    tileUi.isNotEmpty() &&
                    tileUi.all { it.bitmap == null } &&
                    resources.all { TileKey(provider, it.tile) in state.failed }
            return RouteMapUiState(
                sessionLoaded = session != null,
                hasRoute = route.size > 1,
                cameraReady = camera != null,
                tiles = tileUi,
                routePoints =
                    viewport
                        ?.routePoints
                        .orEmpty()
                        .map { MapPointUi(it.x, it.y) }
                        .toImmutableList(),
                provider = provider,
                routeLengthKm = MapProjection.routeLengthMeters(route) / METERS_PER_KM,
                durationMs = session?.activeDurationMs ?: 0L,
                loadingTiles = loading,
                offline = offline,
            )
        }

        private data class LocalState(
            val sessionId: Long = 0L,
            val camera: MapCamera? = null,
            val widthPx: Int = 0,
            val heightPx: Int = 0,
            val bitmaps: Map<TileKey, ImageBitmap> = emptyMap(),
            val requested: Set<TileKey> = emptySet(),
            val failed: Set<TileKey> = emptySet(),
        )

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
            const val ZOOM_STEP = 2f
            const val METERS_PER_KM = 1000f
        }
    }
