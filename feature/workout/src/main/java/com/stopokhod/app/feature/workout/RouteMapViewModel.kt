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
import com.stopokhod.app.core.model.RouteCorrection
import com.stopokhod.app.core.model.RouteGeometry
import com.stopokhod.app.core.model.RouteGpx
import com.stopokhod.app.core.model.RouteKml
import com.stopokhod.app.core.model.RouteMotionValidation
import com.stopokhod.app.core.model.RouteStop
import com.stopokhod.app.core.model.StopDetector
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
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

        private val session: StateFlow<WorkoutSession?> =
            local
                .map { it.sessionId }
                .distinctUntilChanged()
                .flatMapLatest { id -> if (id == 0L) flowOf(null) else workouts.observeSession(id) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

        val uiState: StateFlow<RouteMapUiState> =
            combine(session, settings.settings, local) { current, userSettings, state ->
                buildUiState(current, userSettings, state)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), RouteMapUiState())

        init {
            viewModelScope.launch {
                // The session is loaded asynchronously from Room: fit the camera when the route arrives,
                // not only on the first layout pass (otherwise the map stays at the world fallback).
                session.collect {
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
            val route =
                currentSession()?.let {
                    routeFor(it, settings.settings.value, showOriginal = state.showOriginalRoute)
                } ?: return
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

        /**
         * Switches between the corrected route and the raw recorded route without moving the
         * camera: the user can still pan/zoom or tap "Fit route" after comparing the shapes.
         */
        fun onToggleOriginalRoute() {
            val state = local.value
            val session = currentSession() ?: return
            val userSettings = settings.settings.value
            if (!userSettings.routeCorrectionEnabled || session.route.size <= 1) return
            local.update { it.copy(showOriginalRoute = !state.showOriginalRoute) }
        }

        fun onToggleLap(index: Int) {
            local.update { state ->
                val hidden = if (index in state.hiddenLaps) state.hiddenLaps - index else state.hiddenLaps + index
                state.copy(hiddenLaps = hidden)
            }
        }

        fun suggestedRouteFileName(name: String): String = RouteGpx.fileName(name)

        fun suggestedKmlFileName(name: String): String = RouteKml.fileName(name)

        /** Saves the current route as a named GPX file into the URI the user picked. */
        fun saveRoute(
            name: String,
            documentUri: String,
        ) {
            val session = currentSession() ?: return
            val route = routeFor(session, settings.settings.value, showOriginal = false)
            val trimmed = name.trim().ifEmpty { RouteGpx.DEFAULT_NAME }
            viewModelScope.launch {
                val result =
                    dataManagement.exportRouteGpx(
                        documentUri = documentUri,
                        name = trimmed,
                        route = route,
                        startedAtEpochMs = session.startedAtEpochMs,
                        stops = session.stops,
                    )
                local.update {
                    it.copy(
                        routeSavedName = if (result.isSuccess) trimmed else null,
                        routeSaveFailed = result.isFailure,
                    )
                }
            }
        }

        /** Saves the current route as a named KML file into the URI the user picked. */
        fun saveKml(
            name: String,
            documentUri: String,
        ) {
            val session = currentSession() ?: return
            val route = routeFor(session, settings.settings.value, showOriginal = false)
            val trimmed = name.trim().ifEmpty { RouteKml.DEFAULT_NAME }
            viewModelScope.launch {
                val result =
                    dataManagement.exportRouteKml(
                        documentUri = documentUri,
                        name = trimmed,
                        route = route,
                        startedAtEpochMs = session.startedAtEpochMs,
                        stops = session.stops,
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

        private fun currentSession(): WorkoutSession? = session.value

        private fun ensureCamera() {
            val state = local.value
            if (state.camera != null || state.widthPx <= 0 || state.heightPx <= 0) return
            val session = currentSession() ?: return
            val route = routeFor(session, settings.settings.value, showOriginal = state.showOriginalRoute)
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
            val route = routeFor(session, userSettings, showOriginal = state.showOriginalRoute)
            val placements = MapProjection.viewport(camera, route, state.widthPx, state.heightPx).tiles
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

        @Suppress("LongMethod", "CyclomaticComplexMethod")
        private fun buildUiState(
            session: WorkoutSession?,
            userSettings: UserSettings,
            state: LocalState,
        ): RouteMapUiState {
            val provider = userSettings.mapProvider
            val missingApiKey = provider.requiresApiKey && apiKeyFor(userSettings).isBlank()
            val route = session?.let { routeFor(it, userSettings, showOriginal = state.showOriginalRoute) }.orEmpty()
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
            val motionAnalysis =
                if (session != null && route.size > 1) {
                    RouteMotionValidation.analyze(route, session.samples)
                } else {
                    null
                }
            val motionValidated = session?.motionValidated == true || motionAnalysis?.validated == true
            val confirmedDistance =
                if (session?.motionValidated == true) {
                    session.motionConfirmedDistanceMeters
                } else {
                    motionAnalysis?.confirmedDistanceMeters ?: 0f
                }
            val unconfirmedDistance =
                if (session?.motionValidated == true) {
                    session.motionUnconfirmedDistanceMeters
                } else {
                    motionAnalysis?.unconfirmedDistanceMeters ?: 0f
                }
            val confirmedGapMs =
                if (session?.motionValidated == true) {
                    session.motionGapConfirmedMs
                } else {
                    motionAnalysis?.confirmedGapMs ?: 0L
                }
            val hasViewport = state.widthPx > 0 && state.heightPx > 0
            val stops =
                if (session != null && camera != null && hasViewport) {
                    val detected =
                        if (session.stops.isNotEmpty()) {
                            session.stops
                        } else if (session.route.size > 1) {
                            StopDetector.detect(session.route, session.samples)
                        } else {
                            emptyList()
                        }
                    detected
                        .mapIndexed { index, stop ->
                            val projected =
                                MapProjection.project(
                                    latitude = stop.latitude,
                                    longitude = stop.longitude,
                                    camera = camera,
                                    widthPx = state.widthPx,
                                    heightPx = state.heightPx,
                                )
                            RouteStopUi(
                                index = index + 1,
                                x = projected.x,
                                y = projected.y,
                                durationMs = stop.durationMs,
                            )
                        }.toImmutableList()
                } else {
                    persistentListOf()
                }
            val cleanedRoute =
                session
                    ?.let { loaded ->
                        if (userSettings.routeCorrectionEnabled && loaded.route.size > 1) {
                            RouteCorrection.correctRoute(loaded.route)
                        } else {
                            loaded.route
                        }
                    }.orEmpty()
            val transport =
                session?.let { loaded ->
                    resolveTransport(loaded, cleanedRoute).transport
                } ?: com.stopokhod.app.core.model.RouteTransport.UNKNOWN
            return RouteMapUiState(
                sessionLoaded = session != null,
                hasRoute = route.size > 1,
                cameraReady = camera != null,
                tiles = tileUi,
                routePoints =
                    viewport
                        ?.routePoints
                        .orEmpty()
                        .mapIndexed { index, point ->
                            MapPointUi(
                                x = point.x,
                                y = point.y,
                                lapIndex =
                                    session?.laps?.let { lapIndexAt(route.getOrNull(index)?.elapsedMs ?: 0L, it) } ?: 0,
                                startsNewSegment = point.startsNewSegment,
                                motionConfirmed =
                                    motionAnalysis?.pointVerification?.getOrNull(index)?.let { verification ->
                                        when (verification) {
                                            com.stopokhod.app.core.model.MotionVerification.CONFIRMED -> true
                                            com.stopokhod.app.core.model.MotionVerification.UNCONFIRMED -> false
                                            else -> null
                                        }
                                    },
                            )
                        }.toImmutableList(),
                provider = provider,
                routeLengthKm = MapProjection.routeLengthMeters(route) / METERS_PER_KM,
                routeLengthMeters = MapProjection.routeLengthMeters(route),
                gapDurationMs = RouteGeometry.gapDurationMs(route),
                durationMs = session?.activeDurationMs ?: 0L,
                distanceUnit = userSettings.distanceUnit,
                loadingTiles = loading,
                offline = offline,
                missingApiKey = missingApiKey,
                routeSavedName = state.routeSavedName,
                routeSaveFailed = state.routeSaveFailed,
                showOriginalRoute = state.showOriginalRoute,
                originalRouteAvailable = userSettings.routeCorrectionEnabled && (session?.route?.size ?: 0) > 1,
                laps =
                    if (session != null && session.laps.size > 1) {
                        session.laps
                            .map {
                                com.stopokhod.app.feature.workout
                                    .RouteLapUi(it.index)
                            }.toImmutableList()
                    } else {
                        persistentListOf()
                    },
                hiddenLaps = state.hiddenLaps,
                usesStages = session?.kind == WorkoutKind.FREE,
                stops = stops,
                motionValidated = motionValidated,
                motionConfirmedDistanceMeters = confirmedDistance,
                motionUnconfirmedDistanceMeters = unconfirmedDistance,
                motionConfirmedGapMs = confirmedGapMs,
                transport = transport,
            )
        }

        private fun routeFor(
            session: WorkoutSession,
            userSettings: UserSettings,
            showOriginal: Boolean,
        ): List<com.stopokhod.app.core.model.RoutePoint> =
            if (!showOriginal && userSettings.routeCorrectionEnabled && session.route.size > 1) {
                RouteCorrection.correctRoute(session.route)
            } else {
                session.route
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
            val showOriginalRoute: Boolean = false,
            val hiddenLaps: Set<Int> = emptySet(),
        )

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
            const val ZOOM_STEP = 2f
            const val METERS_PER_KM = 1000f
        }
    }

/** Lap index (1-based) of a route point at [elapsedMs], or 0 when there are no laps. */
internal fun lapIndexAt(
    elapsedMs: Long,
    laps: List<com.stopokhod.app.core.model.WorkoutLap>,
): Int {
    if (laps.isEmpty()) return 0
    var end = 0L
    for (lap in laps) {
        end += lap.durationMs
        if (elapsedMs <= end) return lap.index
    }
    return laps.last().index
}
