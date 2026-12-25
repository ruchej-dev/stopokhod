package com.stopokhod.app.core.model

import org.junit.Assert.assertTrue
import org.junit.Test

/** KML export keeps the full track polyline without map-service routing. */
class RouteKmlTest {
    @Test
    fun `kml contains the line string with every point`() {
        val route =
            listOf(
                RoutePoint(50.652183, 36.181110, 0L),
                RoutePoint(50.651256, 36.181802, 20_000L),
                RoutePoint(50.651358, 36.182488, 40_000L),
            )
        val kml = RouteKml.format(route, "Stadium & loop", 1_700_000_000_000L)

        assertTrue(kml.startsWith("""<?xml version="1.0" encoding="UTF-8"?>"""))
        assertTrue(kml.contains("<name>Stadium &amp; loop</name>"))
        assertTrue(kml.contains("<LineString>"))
        assertTrue(kml.contains("36.1811100,50.6521830,0 36.1818020,50.6512560,0"))
    }

    @Test
    fun `a missing GPS gap splits the route into multiple line strings`() {
        val startLat = 50.6610
        val route =
            listOf(
                RoutePoint(startLat, 36.1830, 0L, 3f),
                RoutePoint(startLat + 0.001, 36.1830, 2_000L, 3f),
                RoutePoint(startLat + 0.15, 36.1830, 1_465_000L, 3f),
                RoutePoint(startLat + 0.151, 36.1830, 1_467_000L, 3f),
            )
        val kml = RouteKml.format(route, "Gap", 0L)
        assertTrue(kml.contains("<MultiGeometry>"))
        assertTrue(Regex("<LineString>").findAll(kml).count() == 2)
    }

    @Test
    fun `file name is a safe kml slug`() {
        assertTrue(RouteKml.fileName("Stadium loop!").endsWith(".kml"))
        assertTrue(RouteKml.fileName("   ").endsWith("route.kml"))
    }
}
