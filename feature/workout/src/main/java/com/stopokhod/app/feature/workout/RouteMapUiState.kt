package com.stopokhod.app.feature.workout

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import com.stopokhod.app.core.model.DistanceUnit
import com.stopokhod.app.core.model.MapProvider
import com.stopokhod.app.core.model.MapTileRef
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@Immutable
data class MapTileUi(
    val tile: MapTileRef,
    val leftFraction: Float,
    val topFraction: Float,
    val rightFraction: Float,
    val bottomFraction: Float,
    val bitmap: ImageBitmap? = null,
)

@Immutable
data class MapPointUi(
    val x: Float,
    val y: Float,
    /** 1-based lap index, or 0 when the route has no laps. */
    val lapIndex: Int = 0,
)

/** One lap in the map legend. */
@Immutable
data class RouteLapUi(
    val index: Int,
)

/** Everything the route map screen renders: tiles, projected polyline and service notes. */
@Immutable
data class RouteMapUiState(
    val sessionLoaded: Boolean = false,
    val hasRoute: Boolean = false,
    val cameraReady: Boolean = false,
    val tiles: ImmutableList<MapTileUi> = persistentListOf(),
    val routePoints: ImmutableList<MapPointUi> = persistentListOf(),
    val provider: MapProvider = MapProvider.OPEN_STREET_MAP,
    val routeLengthKm: Float = 0f,
    val routeLengthMeters: Float = routeLengthKm * 1000f,
    val durationMs: Long = 0L,
    val distanceUnit: DistanceUnit = DistanceUnit.KM,
    val loadingTiles: Boolean = false,
    val offline: Boolean = false,
    val missingApiKey: Boolean = false,
    val routeSavedName: String? = null,
    val routeSaveFailed: Boolean = false,
    val showOriginalRoute: Boolean = false,
    val originalRouteAvailable: Boolean = false,
    val laps: ImmutableList<RouteLapUi> = persistentListOf(),
    val hiddenLaps: Set<Int> = emptySet(),
)
