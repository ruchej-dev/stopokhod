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

    /** Keeps shared Yandex/OSM URLs well below the usual messenger link limits. */
    const val OTHER_MAX_POINTS = 25

    fun googleMapsUrl(route: List<RoutePoint>): String? {
        if (route.size < 2) return null
        val points = sample(route, GOOGLE_MAX_POINTS)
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
        val points = sample(route, OTHER_MAX_POINTS).joinToString("~") { coord(it) }
        return "https://yandex.ru/maps/?rtt=pd&rtext=" + encode(points)
    }

    fun openStreetMapUrl(route: List<RoutePoint>): String? {
        if (route.size < 2) return null
        val points = sample(route, OTHER_MAX_POINTS).joinToString(";") { coord(it) }
        return "https://www.openstreetmap.org/directions?engine=fossgis_osrm_foot&route=" + encode(points)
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
