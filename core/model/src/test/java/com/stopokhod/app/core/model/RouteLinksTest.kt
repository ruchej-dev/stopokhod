package com.stopokhod.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Public map links and GPX export of a recorded workout route. */
class RouteLinksTest {
    private val route =
        listOf(
            RoutePoint(55.7558, 37.6173, 0L),
            RoutePoint(55.7565, 37.6185, 5_000L),
            RoutePoint(55.7580, 37.6200, 10_000L),
        )

    @Test
    fun `google maps link carries origin destination and walking mode`() {
        val url = RouteLinks.googleMapsUrl(route)!!
        assertTrue(url.startsWith("https://www.google.com/maps/dir/?api=1"))
        assertTrue(url.contains("travelmode=walking"))
        assertTrue(url.contains("origin=55.75580,37.61730"))
        assertTrue(url.contains("destination=55.75800,37.62000"))
        assertTrue(url.contains("waypoints=55.75650%2C37.61850"))
    }

    @Test
    fun `google waypoints are capped at nine`() {
        val longRoute = (0..100).map { RoutePoint(55.75 + it * 0.0001, 37.62 + it * 0.0001, it * 1000L) }
        val url = RouteLinks.googleMapsUrl(longRoute)!!
        val waypoints = url.substringAfter("waypoints=").substringBefore("&").split("%7C")
        assertEquals(9, waypoints.size)
    }

    @Test
    fun `yandex and osm links contain the route points`() {
        val yandex = RouteLinks.yandexMapsUrl(route)!!
        val osm = RouteLinks.openStreetMapUrl(route)!!
        assertTrue(yandex.startsWith("https://yandex.ru/maps/?rtt=pd&rtext="))
        assertTrue(yandex.contains("55.75580%2C37.61730"))
        assertTrue(osm.contains("openstreetmap.org/directions"))
        assertTrue(osm.contains("55.75580%2C37.61730"))
    }

    @Test
    fun `fewer than two points produces no links`() {
        assertNull(RouteLinks.googleMapsUrl(emptyList()))
        assertNull(RouteLinks.yandexMapsUrl(listOf(RoutePoint(55.0, 37.0, 0L))))
        assertNull(RouteLinks.openStreetMapUrl(emptyList()))
    }
}
