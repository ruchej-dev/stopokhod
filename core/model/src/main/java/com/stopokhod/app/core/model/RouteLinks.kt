package com.stopokhod.app.core.model

import java.net.URLEncoder
import java.util.Locale

/**
 * Builds public map links for a recorded route: external map apps (Google/Yandex/OSM) and
 * text shared to messengers. Pure Kotlin so it is unit-tested without Android.
 */
object RouteLinks {
    /** Google Maps directions accepts at most 9 intermediate waypoints. */
    const val GOOGLE_MAX_POINTS = 11

    /** Keeps shared Yandex/OSM URLs short: only key turns, no waypoint pins on every sample. */
    const val OTHER_MAX_POINTS = 12

    /** Douglas-Peucker tolerance in meters: drops GPS jitter while keeping real turns. */
    const val SIMPLIFY_TOLERANCE_METERS = 15.0

    fun googleMapsUrl(route: List<RoutePoint>): String? {
        if (route.size < 2) return null
        val points = sample(simplify(route), GOOGLE_MAX_POINTS)
        val origin = coord(points.first())
        val destination = coord(points.last())
        val waypoints =
            if (points.size > 2) {
                "&waypoints=" + encode(points.subList(1, points.size - 1).joinToString("|") { coord(it) })
            } else {
                ""
            }
        return "https://www.google.com/maps/dir/?api=1&travelmode=walking" +
            "&origin=$origin&destination=$destination$waypoints"
    }

    fun yandexMapsUrl(route: List<RoutePoint>): String? {
        if (route.size < 2) return null
        val points = sample(simplify(route), OTHER_MAX_POINTS).joinToString("~") { coord(it) }
        return "https://yandex.ru/maps/?rtt=pd&rtext=" + encode(points)
    }

    fun openStreetMapUrl(route: List<RoutePoint>): String? {
        if (route.size < 2) return null
        val points = sample(simplify(route), OTHER_MAX_POINTS).joinToString(";") { coord(it) }
        return "https://www.openstreetmap.org/directions?engine=fossgis_osrm_foot&route=" + encode(points)
    }

    /**
     * Ramer-Douglas-Peucker simplification in local meters: collinear and noisy points collapse
     * into straight segments, while turns farther than [SIMPLIFY_TOLERANCE_METERS] are kept.
     */
    internal fun simplify(
        route: List<RoutePoint>,
        toleranceMeters: Double = SIMPLIFY_TOLERANCE_METERS,
    ): List<RoutePoint> {
        if (route.size <= 2) return route
        val reference = route.first()
        val metersPerDegreeLat = 110_540.0
        val metersPerDegreeLon = 111_320.0 * kotlin.math.cos(Math.toRadians(reference.latitude))
        val xs = DoubleArray(route.size) { (route[it].longitude - reference.longitude) * metersPerDegreeLon }
        val ys = DoubleArray(route.size) { (route[it].latitude - reference.latitude) * metersPerDegreeLat }
        val keep = BooleanArray(route.size)
        keep[0] = true
        keep[route.lastIndex] = true
        val stack = ArrayDeque<IntRange>()
        stack.addLast(0..route.lastIndex)
        while (stack.isNotEmpty()) {
            val range = stack.removeLast()
            if (range.last - range.first < 2) continue
            var maxDistance = 0.0
            var index = -1
            for (candidate in range.first + 1 until range.last) {
                val distance =
                    pointToSegmentMeters(
                        xs[candidate],
                        ys[candidate],
                        xs[range.first],
                        ys[range.first],
                        xs[range.last],
                        ys[range.last],
                    )
                if (distance > maxDistance) {
                    maxDistance = distance
                    index = candidate
                }
            }
            if (index >= 0 && maxDistance > toleranceMeters) {
                keep[index] = true
                stack.addLast(range.first..index)
                stack.addLast(index..range.last)
            }
        }
        return route.filterIndexed { index, _ -> keep[index] }
    }

    private fun pointToSegmentMeters(
        px: Double,
        py: Double,
        ax: Double,
        ay: Double,
        bx: Double,
        by: Double,
    ): Double {
        val dx = bx - ax
        val dy = by - ay
        val lengthSquared = dx * dx + dy * dy
        if (lengthSquared == 0.0) return kotlin.math.hypot(px - ax, py - ay)
        val t = (((px - ax) * dx + (py - ay) * dy) / lengthSquared).coerceIn(0.0, 1.0)
        val projectionX = ax + t * dx
        val projectionY = ay + t * dy
        return kotlin.math.hypot(px - projectionX, py - projectionY)
    }

    /** Evenly samples the route while always keeping the first and last points. */
    internal fun sample(
        route: List<RoutePoint>,
        maxPoints: Int,
    ): List<RoutePoint> {
        if (route.size <= maxPoints) return route
        val result = ArrayList<RoutePoint>(maxPoints)
        val step = (route.size - 1).toDouble() / (maxPoints - 1)
        for (index in 0 until maxPoints) {
            val routeIndex = (index * step).toInt().coerceIn(0, route.lastIndex)
            val point = route[routeIndex]
            if (result.lastOrNull() != point) result += point
        }
        if (result.last() != route.last()) result[result.lastIndex] = route.last()
        return result
    }

    private fun coord(point: RoutePoint): String =
        String.format(Locale.US, "%.5f,%.5f", point.latitude, point.longitude)

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name()).replace("%7E", "~")
}
