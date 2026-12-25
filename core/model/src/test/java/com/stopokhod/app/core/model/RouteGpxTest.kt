package com.stopokhod.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** GPX serializer and file naming for saved routes. */
class RouteGpxTest {
    @Test
    fun `gpx contains metadata name escaped track points and times`() {
        val route =
            listOf(
                RoutePoint(55.7558, 37.6173, 0L),
                RoutePoint(55.7565, 37.6185, 5_000L),
            )
        val gpx = RouteGpx.format(route, "Park & loop <1>", startedAtEpochMs = 1_700_000_000_000L)

        assertTrue(gpx.startsWith("""<?xml version="1.0" encoding="UTF-8"?>"""))
        assertTrue(gpx.contains("<name>Park &amp; loop &lt;1&gt;</name>"))
        assertTrue(gpx.contains("""<trkpt lat="55.7558" lon="37.6173">"""))
        assertTrue(gpx.contains("<time>2023-11-14T22:13:20Z</time>"))
        assertTrue(gpx.contains("<time>2023-11-14T22:13:25Z</time>"))
        assertTrue(gpx.trim().endsWith("</gpx>"))
    }

    @Test
    fun `empty name falls back to the default track name`() {
        val gpx = RouteGpx.format(emptyList(), "  ", 0L)
        assertTrue(gpx.contains("<name>${RouteGpx.DEFAULT_NAME}</name>"))
    }

    @Test
    fun `a missing GPS gap splits the track into separate trkseg elements`() {
        val startLat = 50.6610
        val route =
            listOf(
                RoutePoint(startLat, 36.1830, 0L, 3f),
                RoutePoint(startLat + 0.001, 36.1830, 2_000L, 3f),
                RoutePoint(startLat + 0.15, 36.1830, 1_465_000L, 3f),
                RoutePoint(startLat + 0.151, 36.1830, 1_467_000L, 3f),
            )
        val gpx = RouteGpx.format(route, "Gap", 0L)
        assertEquals(2, Regex("<trkseg>").findAll(gpx).count())
    }

    @Test
    fun `file name is a safe gpx slug`() {
        assertEquals("stopokhod-morning-loop.gpx", RouteGpx.fileName(" Morning loop! "))
        assertEquals("stopokhod-route.gpx", RouteGpx.fileName("   "))
        assertEquals("stopokhod-route.gpx", RouteGpx.fileName("!!!"))
        assertEquals("stopokhod-вечерний-круг.gpx", RouteGpx.fileName("Вечерний круг"))
    }

    @Test
    fun `multiple tracks are written into one gpx`() {
        val gpx =
            RouteGpx.formatMultiple(
                listOf(
                    RouteGpx.Track("First", 1_700_000_000_000L, listOf(RoutePoint(55.75, 37.60, 0L, 4f))),
                    RouteGpx.Track("Second", 1_700_000_100_000L, listOf(RoutePoint(55.76, 37.61, 0L, 4f))),
                ),
            )
        assertTrue(gpx.contains("<name>First</name>"))
        assertTrue(gpx.contains("<name>Second</name>"))
        assertEquals(2, Regex("<trk>").findAll(gpx).count())
    }
}
