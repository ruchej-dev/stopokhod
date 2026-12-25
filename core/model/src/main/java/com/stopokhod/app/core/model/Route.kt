package com.stopokhod.app.core.model

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan

/** Tile map providers; attribution is shown in the UI and CARTO requires a free API key. */
enum class MapProvider(
    val maxZoom: Double,
) {
    OPEN_STREET_MAP(19.0),
    OPEN_TOPO_MAP(17.0),
    CARTO_LIGHT(20.0),
    CARTO_DARK(20.0),
    GOOGLE_MAPS(20.0),
    ;

    /** True when the tile endpoint rejects requests without a user-provided API key. */
    val requiresApiKey: Boolean
        get() = this == CARTO_LIGHT || this == CARTO_DARK || this == GOOGLE_MAPS
}

/**
 * Detail of the recorded route: how often a location point is written.
 *
 * Coarser intervals save battery and mobile traffic; finer intervals give a smoother line.
 */
enum class RouteDetail(
    val intervalMs: Long,
    val minDistanceMeters: Float,
) {
    ECONOMY(intervalMs = 10_000L, minDistanceMeters = 20f),
    NORMAL(intervalMs = 5_000L, minDistanceMeters = 10f),
    DETAILED(intervalMs = 2_000L, minDistanceMeters = 5f),
}

/** One recorded location of the workout route. */
data class RoutePoint(
    val latitude: Double,
    val longitude: Double,
    val elapsedMs: Long,
    val accuracyMeters: Float = 0f,
    /** True when accelerometer motion confirmed this point's movement; null when unverified. */
    val motionConfirmed: Boolean? = null,
    /** Confidence of [motionConfirmed] in `0..1`, or null when unverified. */
    val motionConfidence: Float? = null,
)

/** Identifies one map tile in the slippy-tile scheme. */
data class MapTileRef(
    val zoom: Int,
    val x: Int,
    val y: Int,
)

/** A tile placed on screen; all coordinates are fractions of the viewport (0..1). */
data class MapTilePlacement(
    val tile: MapTileRef,
    val leftFraction: Float,
    val topFraction: Float,
    val rightFraction: Float,
    val bottomFraction: Float,
)

/** A route point projected to viewport fractions (0..1). */
data class MapPointFraction(
    val x: Float,
    val y: Float,
    /** True when the point starts a new continuous segment after a GPS gap. */
    val startsNewSegment: Boolean = false,
)

/** Camera of the route map: Web Mercator normalized center and zoom level. */
data class MapCamera(
    val centerX: Double,
    val centerY: Double,
    val zoom: Double,
)

/** Everything the map screen draws for the current camera. */
data class MapViewport(
    val camera: MapCamera,
    val tiles: List<MapTilePlacement>,
    val routePoints: List<MapPointFraction>,
)

/**
 * Geometry helpers that treat missing-GPS gaps as breaks in the track rather than straight lines.
 *
 * A gap is a pair of consecutive accepted points separated by more than [GAP_SECONDS] seconds of
 * active time and more than [MIN_GAP_DISTANCE_METERS] metres. Stationary periods and slow walking
 * with rare fixes keep the distance small and therefore do not split the route. All route length,
 * preview, map and export code goes through these helpers.
 */
object RouteGeometry {
    const val GAP_SECONDS = 30.0
    const val MIN_GAP_DISTANCE_METERS = 100.0

    fun isGap(
        first: RoutePoint,
        second: RoutePoint,
    ): Boolean {
        val seconds = (second.elapsedMs - first.elapsedMs) / 1000.0
        if (seconds <= GAP_SECONDS) return false
        val distance =
            MapProjection.distanceMeters(
                first.latitude,
                first.longitude,
                second.latitude,
                second.longitude,
            )
        return distance > MIN_GAP_DISTANCE_METERS
    }

    /** Splits [route] into continuous segments, breaking at every missing-GPS gap. */
    fun splitSegments(route: List<RoutePoint>): List<List<RoutePoint>> {
        if (route.isEmpty()) return emptyList()
        val segments = mutableListOf<MutableList<RoutePoint>>()
        var current = mutableListOf<RoutePoint>()
        segments += current
        route.forEachIndexed { index, point ->
            if (index > 0 && isGap(route[index - 1], point)) {
                current = mutableListOf<RoutePoint>()
                segments += current
            }
            current += point
        }
        return segments
    }

    /** Recorded length of [route] in metres, excluding chords across missing-GPS gaps. */
    fun lengthMeters(route: List<RoutePoint>): Float =
        splitSegments(route)
            .sumOf { segment ->
                if (segment.size < 2) {
                    0.0
                } else {
                    var total = 0.0
                    for (index in 1 until segment.size) {
                        val previous = segment[index - 1]
                        val current = segment[index]
                        total +=
                            MapProjection.distanceMeters(
                                previous.latitude,
                                previous.longitude,
                                current.latitude,
                                current.longitude,
                            )
                    }
                    total
                }
            }.toFloat()

    /** Total active time lost inside missing-GPS gaps, in milliseconds. */
    fun gapDurationMs(route: List<RoutePoint>): Long {
        var total = 0L
        for (index in 1 until route.size) {
            val previous = route[index - 1]
            val current = route[index]
            if (isGap(previous, current)) {
                total += (current.elapsedMs - previous.elapsedMs).coerceAtLeast(0L)
            }
        }
        return total
    }

    /** Distance between two consecutive points, or zero when they are separated by a gap. */
    fun stepMeters(
        first: RoutePoint,
        second: RoutePoint,
    ): Double =
        if (isGap(first, second)) {
            0.0
        } else {
            MapProjection.distanceMeters(first.latitude, first.longitude, second.latitude, second.longitude)
        }
}

/**
 * Pure Web Mercator projection and viewport math for the route map.
 *
 * Everything is normalized to a 0..1 world square, so the math is independent of Android and
 * unit-tested; the composable only draws tiles and the polyline from [MapViewport].
 */
@Suppress("TooManyFunctions")
object MapProjection {
    const val TILE_SIZE_PX = 256f
    const val MIN_ZOOM = 2.0
    const val MAX_ZOOM = 19.0
    private const val FIT_MARGIN = 0.8
    private const val MAX_LATITUDE = 85.0511
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun lonToWorldX(lon: Double): Double = ((lon + 180.0) / 360.0).coerceIn(0.0, 1.0)

    fun latToWorldY(lat: Double): Double {
        val clamped = lat.coerceIn(-MAX_LATITUDE, MAX_LATITUDE)
        val rad = Math.toRadians(clamped)
        val value = (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0
        return value.coerceIn(0.0, 1.0)
    }

    fun worldXToLon(x: Double): Double = x.coerceIn(0.0, 1.0) * 360.0 - 180.0

    fun worldYToLat(y: Double): Double {
        val n = PI - 2.0 * PI * y.coerceIn(0.0, 1.0)
        return Math.toDegrees(atan(sinh(n)))
    }

    fun distanceMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
    ): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a =
            kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                kotlin.math.sin(dLon / 2) * kotlin.math.sin(dLon / 2)
        return EARTH_RADIUS_METERS * atan2Sqrt(a)
    }

    fun routeLengthMeters(points: List<RoutePoint>): Float = RouteGeometry.lengthMeters(points)

    /**
     * Normalizes a route to viewport fractions (0..1) for compact previews such as history cards.
     *
     * Longitude is scaled by the cosine of the mean latitude so local route shapes stay
     * undistorted, both axes share one scale to preserve the aspect ratio, and the result is
     * centered with a margin. Returns an empty list for degenerate routes (fewer than two
     * distinct points), so callers can hide the preview instead of drawing a dot.
     */
    @Suppress("LongMethod", "ReturnCount")
    fun routeThumbnail(
        route: List<RoutePoint>,
        maxPoints: Int = 64,
        margin: Float = 0.12f,
    ): List<MapPointFraction> {
        if (route.size < 2 || maxPoints < 2) return emptyList()
        val segments = RouteGeometry.splitSegments(route).filter { it.isNotEmpty() }
        if (segments.isEmpty()) return emptyList()
        val meanLat = route.sumOf { it.latitude } / route.size
        val lonScale = cos(Math.toRadians(meanLat))
        val allXs = route.map { it.longitude * lonScale }
        val allYs = route.map { it.latitude }
        val minX = allXs.min()
        val maxX = allXs.max()
        val minY = allYs.min()
        val maxY = allYs.max()
        val span = maxOf(maxX - minX, maxY - minY)
        if (span <= 1e-12) return emptyList()
        val centerX = (minX + maxX) / 2.0
        val centerY = (minY + maxY) / 2.0
        val usable = (1f - 2f * margin.coerceIn(0f, 0.45f)).toDouble()

        fun project(point: RoutePoint): MapPointFraction {
            val x = 0.5 + (point.longitude * lonScale - centerX) / span * usable
            val y = 0.5 - (point.latitude - centerY) / span * usable
            return MapPointFraction(x.toFloat().coerceIn(0f, 1f), y.toFloat().coerceIn(0f, 1f))
        }
        if (segments.size == 1) {
            val segment = segments.first()
            if (segment.size < 2) return emptyList()
            val sampled =
                if (segment.size <= maxPoints) {
                    segment
                } else {
                    List(maxPoints) { index -> segment[index * (segment.size - 1) / (maxPoints - 1)] }
                }
            return sampled.map(::project)
        }
        val budget = maxPoints.coerceAtLeast(segments.size)
        val totalSize = segments.sumOf { it.size }
        var remaining = budget - segments.size
        val allocations =
            segments
                .map { segment ->
                    val extra = if (totalSize > 0) (remaining * segment.size / totalSize) else 0
                    1 + extra
                }.toMutableList()
        var leftover = budget - allocations.sum()
        var index = 0
        while (leftover > 0) {
            allocations[index % allocations.size]++
            leftover--
            index++
        }
        val result = mutableListOf<MapPointFraction>()
        segments.forEachIndexed { segmentIndex, segment ->
            val count = allocations[segmentIndex].coerceAtMost(segment.size).coerceAtLeast(1)
            val sampled =
                if (count >= segment.size) {
                    segment
                } else if (count == 1) {
                    listOf(segment.first())
                } else {
                    List(count) { pointIndex ->
                        segment[pointIndex * (segment.size - 1) / (count - 1)]
                    }
                }
            sampled.forEachIndexed { pointIndex, point ->
                val projected = project(point)
                result +=
                    if (pointIndex == 0) {
                        projected.copy(startsNewSegment = true)
                    } else {
                        projected
                    }
            }
        }
        return result
    }

    /** Fits the whole route into the viewport with a small margin. */
    fun fitRoute(
        route: List<RoutePoint>,
        widthPx: Int,
        heightPx: Int,
    ): MapCamera {
        if (route.isEmpty() || widthPx <= 0 || heightPx <= 0) return MapCamera(0.5, 0.5, 3.0)
        var minX = Double.MAX_VALUE
        var maxX = -Double.MAX_VALUE
        var minY = Double.MAX_VALUE
        var maxY = -Double.MAX_VALUE
        route.forEach { point ->
            val x = lonToWorldX(point.longitude)
            val y = latToWorldY(point.latitude)
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y
        }
        val centerX = (minX + maxX) / 2.0
        val centerY = (minY + maxY) / 2.0
        val spanX = (maxX - minX).coerceAtLeast(1e-6)
        val spanY = (maxY - minY).coerceAtLeast(1e-6)
        val scale = min(widthPx * FIT_MARGIN / spanX, heightPx * FIT_MARGIN / spanY)
        val zoom = log2(scale / TILE_SIZE_PX).coerceIn(MIN_ZOOM, MAX_ZOOM)
        return MapCamera(centerX, centerY, zoom)
    }

    fun panCamera(
        camera: MapCamera,
        dxPx: Float,
        dyPx: Float,
    ): MapCamera {
        val scale = scalePx(camera.zoom)
        return camera.copy(
            centerX = (camera.centerX - dxPx / scale).coerceIn(0.0, 1.0),
            centerY = (camera.centerY - dyPx / scale).coerceIn(0.0, 1.0),
        )
    }

    fun zoomCamera(
        camera: MapCamera,
        factor: Float,
        focusXFraction: Float,
        focusYFraction: Float,
        widthPx: Int,
        heightPx: Int,
    ): MapCamera {
        if (factor <= 0f || !factor.isFinite()) return camera
        val newZoom = (camera.zoom + log2(factor.toDouble())).coerceIn(MIN_ZOOM, MAX_ZOOM)
        if (newZoom == camera.zoom) return camera
        val oldScale = scalePx(camera.zoom)
        val newScale = scalePx(newZoom)
        val offsetScreenX = (focusXFraction - 0.5f) * widthPx.coerceAtLeast(1)
        val offsetScreenY = (focusYFraction - 0.5f) * heightPx.coerceAtLeast(1)
        val worldX = camera.centerX + offsetScreenX / oldScale
        val worldY = camera.centerY + offsetScreenY / oldScale
        return MapCamera(
            centerX = (worldX - offsetScreenX / newScale).coerceIn(0.0, 1.0),
            centerY = (worldY - offsetScreenY / newScale).coerceIn(0.0, 1.0),
            zoom = newZoom,
        )
    }

    /** Projects one geo point into viewport fractions for markers and overlays. */
    fun project(
        latitude: Double,
        longitude: Double,
        camera: MapCamera,
        widthPx: Int,
        heightPx: Int,
    ): MapPointFraction =
        pointFraction(latitude, longitude, camera, widthPx.coerceAtLeast(1), heightPx.coerceAtLeast(1))

    fun viewport(
        camera: MapCamera,
        route: List<RoutePoint>,
        widthPx: Int,
        heightPx: Int,
    ): MapViewport {
        val width = widthPx.coerceAtLeast(1)
        val height = heightPx.coerceAtLeast(1)
        return MapViewport(
            camera = camera,
            tiles = tilePlacements(camera, width, height),
            routePoints =
                route.mapIndexed { index, point ->
                    pointFraction(point.latitude, point.longitude, camera, width, height).copy(
                        startsNewSegment = index == 0 || RouteGeometry.isGap(route[index - 1], point),
                    )
                },
        )
    }
}

private const val MAX_VISIBLE_TILES = 48

private fun tilePlacements(
    camera: MapCamera,
    width: Int,
    height: Int,
): List<MapTilePlacement> {
    val scale = scalePx(camera.zoom)
    // Tiles exist only on integer zoom levels; fetch the nearest level and place it in the
    // continuous camera grid so labels stay aligned with the route at fractional zoom.
    val zoomInt = camera.zoom.roundToInt().coerceIn(MapProjection.MIN_ZOOM.toInt(), MapProjection.MAX_ZOOM.toInt())
    val count = 2.0.pow(zoomInt)
    val halfWorldW = width / 2.0 / scale
    val halfWorldH = height / 2.0 / scale
    val minTileX = floor((camera.centerX - halfWorldW) * count).toInt().coerceIn(0, count.toInt() - 1)
    val maxTileX = floor((camera.centerX + halfWorldW) * count).toInt().coerceIn(0, count.toInt() - 1)
    val minTileY = floor((camera.centerY - halfWorldH) * count).toInt().coerceIn(0, count.toInt() - 1)
    val maxTileY = floor((camera.centerY + halfWorldH) * count).toInt().coerceIn(0, count.toInt() - 1)
    val placements = mutableListOf<MapTilePlacement>()
    for (tileY in minTileY..maxTileY) {
        for (tileX in minTileX..maxTileX) {
            val left = ((tileX / count - camera.centerX) * scale + width / 2.0) / width
            val right = (((tileX + 1) / count - camera.centerX) * scale + width / 2.0) / width
            val top = ((tileY / count - camera.centerY) * scale + height / 2.0) / height
            val bottom = (((tileY + 1) / count - camera.centerY) * scale + height / 2.0) / height
            val visibleX = right > 0.0 && left < 1.0
            val visibleY = bottom > 0.0 && top < 1.0
            if (!visibleX || !visibleY) continue
            placements +=
                MapTilePlacement(
                    tile = MapTileRef(zoom = zoomInt, x = tileX, y = tileY),
                    leftFraction = left.toFloat(),
                    topFraction = top.toFloat(),
                    rightFraction = right.toFloat(),
                    bottomFraction = bottom.toFloat(),
                )
            if (placements.size >= MAX_VISIBLE_TILES) return placements
        }
    }
    return placements
}

private fun pointFraction(
    latitude: Double,
    longitude: Double,
    camera: MapCamera,
    width: Int,
    height: Int,
): MapPointFraction {
    val scale = scalePx(camera.zoom)
    val x = ((MapProjection.lonToWorldX(longitude) - camera.centerX) * scale + width / 2.0) / width
    val y = ((MapProjection.latToWorldY(latitude) - camera.centerY) * scale + height / 2.0) / height
    return MapPointFraction(x.toFloat(), y.toFloat())
}

private fun scalePx(zoom: Double): Double = MapProjection.TILE_SIZE_PX.toDouble() * 2.0.pow(zoom)

private fun atan2Sqrt(value: Double): Double {
    val clamped = value.coerceIn(0.0, 1.0)
    return 2.0 * atan(kotlin.math.sqrt(clamped) / kotlin.math.sqrt(1.0 - clamped))
}
