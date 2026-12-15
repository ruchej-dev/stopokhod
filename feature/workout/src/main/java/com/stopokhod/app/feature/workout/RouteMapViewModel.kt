package com.stopokhod.app.feature.workout

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.core.data.DataManagement
import com.stopokhod.app.core.data.MapTileRepository
import com.stopokhod.app.core.data.WorkoutRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.MapCamera
import com.stopokhod.app.core.model.MapProjection
import com.stopokhod.app.core.model.MapProvider
import com.stopokhod.app.core.model.MapTileRef
import com.stopokhod.app.core.model.RouteGpx
import com.stopokhod.app.core.model.RouteLinks
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.WorkoutSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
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
        private val dataManagement: DataManagement,
    ) : ViewModel() {
        private val local = MutableStateFlow(LocalState())
        private var tileSource = settings.settings.value.let { it.mapProvider to apiKeyFor(it) }

        val uiState: StateFlow<RouteMapUiState> =
            combine(workouts.sessions, settings.settings, local) { sessions, userSettings, state ->
                buildUiState(sessions, userSettings, state)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), RouteMapUiState())

        init {
            viewModelScope.launch {
                // Sessions are loaded asynchronously from Room: fit the camera when the route arrives,
                // not only on the first layout pass (otherwise the map stays at the world fallback).
                workouts.sessions.collect {
                    ensureCamera()
                    refreshTiles()
                }
            }
            viewModelScope.launch {
                settings.settings
                    .map { it.mapProvider to apiKeyFor(it) }
                    .drop(1)
                    .collect { source ->
                        if (source != tileSource) {
                            tileSource = source
                            local.update { state ->
                                state.copy(bitmaps = emptyMap(), requested = emptySet(), failed = emptySet())
                            }
                            refreshTiles()
                        }
                    }
            }
        }

        fun load(sessionId: Long) {
            val state = local.value
            if (state.sessionId != sessionId) {
                local.update {
                    LocalState(sessionId = sessionId, widthPx = state.widthPx, heightPx = state.heightPx)
                }
            }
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
            local.update { it.copy(camera = camera, failed = emptySet()) }
            refreshTiles()
        }

        fun onRetryTiles() {
            local.update { it.copy(failed = emptySet()) }
            refreshTiles()
        }

        fun suggestedRouteFileName(name: String): String = RouteGpx.fileName(name)

        /** Saves the current route as a named GPX file into the URI the user picked. */
        fun saveRoute(
            name: String,
            documentUri: String,
        ) {
            val session = currentSession() ?: return
            val trimmed = name.trim().ifEmpty { RouteGpx.DEFAULT_NAME }
            viewModelScope.launch {
                val result =
                    dataManagement.exportRouteGpx(
                        documentUri = documentUri,
                        name = trimmed,
                        route = session.route,
                        startedAtEpochMs = session.startedAtEpochMs,
                    )
                local.update {
                    it.copy(
                        routeSavedName = if (result.isSuccess) trimmed else null,
                        routeSaveFailed = result.isFailure,
                    )
                }
            }
        }

        fun clearRouteSaveResult() {
            local.update { it.copy(routeSavedName = null, routeSaveFailed = false) }
        }

        private fun currentSession(): WorkoutSession? =
            workouts.sessions.value.firstOrNull { it.id == local.value.sessionId }

        private fun ensureCamera() {
            val state = local.value
            if (state.camera != null || state.widthPx <= 0 || state.heightPx <= 0) return
            val route = currentSession()?.route.orEmpty()
            if (route.size <= 1) return
            val camera = MapProjection.fitRoute(route, state.widthPx, state.heightPx)
            local.update { it.copy(camera = clampZoom(camera, settings.mapProvider.value)) }
        }

        private fun refreshTiles() {
            val state = local.value
            val camera = state.camera ?: return
            val session = currentSession() ?: return
            val userSettings = settings.settings.value
            if (!canLoadTiles(state, session, userSettings)) return
            val provider = userSettings.mapProvider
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
            keys.forEach(::loadTile)
        }

        private fun canLoadTiles(
            state: LocalState,
            session: WorkoutSession,
            userSettings: UserSettings,
        ): Boolean {
            if (state.widthPx <= 0 || state.heightPx <= 0 || session.route.isEmpty()) return false
            val provider = userSettings.mapProvider
            return !provider.requiresApiKey || apiKeyFor(userSettings).isNotBlank()
        }

        private fun loadTile(key: TileKey) {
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

        private fun clampZoom(
            camera: MapCamera,
            provider: MapProvider,
        ): MapCamera = camera.copy(zoom = camera.zoom.coerceAtMost(provider.maxZoom))

        private fun buildUiState(
            sessions: List<WorkoutSession>,
            userSettings: UserSettings,
            state: LocalState,
        ): RouteMapUiState {
            val provider = userSettings.mapProvider
            val missingApiKey = provider.requiresApiKey && apiKeyFor(userSettings).isBlank()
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
                    !missingApiKey &&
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
                missingApiKey = missingApiKey,
                routeSavedName = state.routeSavedName,
                routeSaveFailed = state.routeSaveFailed,
                googleMapsUrl = RouteLinks.googleMapsUrl(route),
                yandexMapsUrl = RouteLinks.yandexMapsUrl(route),
                openStreetMapUrl = RouteLinks.openStreetMapUrl(route),
            )
        }

        private fun apiKeyFor(userSettings: UserSettings): String =
            when (userSettings.mapProvider) {
                MapProvider.GOOGLE_MAPS -> userSettings.googleApiKey
                else -> userSettings.cartoApiKey
            }

        private data class LocalState(
            val sessionId: Long = 0L,
            val camera: MapCamera? = null,
            val widthPx: Int = 0,
            val heightPx: Int = 0,
            val bitmaps: Map<TileKey, ImageBitmap> = emptyMap(),
            val requested: Set<TileKey> = emptySet(),
            val failed: Set<TileKey> = emptySet(),
            val routeSavedName: String? = null,
            val routeSaveFailed: Boolean = false,
        )

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
            const val ZOOM_STEP = 2f
            const val METERS_PER_KM = 1000f
        }
    }
