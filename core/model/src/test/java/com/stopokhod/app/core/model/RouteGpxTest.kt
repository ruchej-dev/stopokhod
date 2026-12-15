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
    fun `file name is a safe gpx slug`() {
        assertEquals("stopokhod-morning-loop.gpx", RouteGpx.fileName(" Morning loop! "))
        assertEquals("stopokhod-route.gpx", RouteGpx.fileName("   "))
        assertEquals("stopokhod-route.gpx", RouteGpx.fileName("!!!"))
        assertEquals("stopokhod-вечерний-круг.gpx", RouteGpx.fileName("Вечерний круг"))
    }
}
