package com.stopokhod.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Web Mercator projection, route length and viewport math of the route map. */
class MapProjectionTest {
    @Test
    fun `world coordinates round-trip back to latitude and longitude`() {
        val lat = 55.7558
        val lon = 37.6173
        val x = MapProjection.lonToWorldX(lon)
        val y = MapProjection.latToWorldY(lat)

        assertEquals(lon, MapProjection.worldXToLon(x), 0.0001)
        assertEquals(lat, MapProjection.worldYToLat(y), 0.0001)
    }

    @Test
    fun `haversine distance matches a known one degree of latitude`() {
        val meters = MapProjection.distanceMeters(0.0, 0.0, 1.0, 0.0)

        assertEquals(111_195.0, meters, 500.0)
    }

    @Test
    fun `route length sums point to point distances`() {
        val route =
            listOf(
                RoutePoint(55.0, 37.0, 0L),
                RoutePoint(55.001, 37.0, 1_000L),
                RoutePoint(55.002, 37.0, 2_000L),
            )

        val length = MapProjection.routeLengthMeters(route)

        assertEquals(222.4f, length, 3f)
    }

    @Test
    fun `fit route centers the bounding box and places points inside the screen`() {
        val route =
            listOf(
                RoutePoint(55.75, 37.60, 0L),
                RoutePoint(55.76, 37.63, 60_000L),
            )

        val camera = MapProjection.fitRoute(route, widthPx = 1000, heightPx = 1600)
        val viewport = MapProjection.viewport(camera, route, widthPx = 1000, heightPx = 1600)

        assertEquals(2, viewport.routePoints.size)
        viewport.routePoints.forEach { point ->
            assertTrue("x=${point.x}", point.x in 0f..1f)
            assertTrue("y=${point.y}", point.y in 0f..1f)
        }
        assertEquals(0.5f, viewport.routePoints[0].x + viewport.routePoints[1].x, 1f)
    }

    @Test
    fun `viewport lists tiles covering the screen`() {
        val camera = MapCamera(centerX = 0.5, centerY = 0.5, zoom = 4.0)

        val viewport = MapProjection.viewport(camera, emptyList(), widthPx = 800, heightPx = 800)

        assertTrue(viewport.tiles.isNotEmpty())
        viewport.tiles.forEach { placement ->
            assertEquals(4, placement.tile.zoom)
            assertTrue(placement.rightFraction > 0f && placement.leftFraction < 1f)
            assertTrue(placement.bottomFraction > 0f && placement.topFraction < 1f)
        }
    }

    @Test
    fun `fractional zoom fetches integer zoom tiles aligned with the route`() {
        val route = listOf(RoutePoint(55.7558, 37.6173, 0L), RoutePoint(55.7580, 37.6200, 10_000L))
        val camera =
            MapCamera(
                centerX = MapProjection.lonToWorldX(37.6173),
                centerY = MapProjection.latToWorldY(55.7558),
                zoom = 15.4,
            )

        val viewport = MapProjection.viewport(camera, route, widthPx = 800, heightPx = 1200)

        val point = viewport.routePoints.first()
        val covering =
            viewport.tiles.first { tile ->
                point.x.toDouble() in tile.leftFraction..tile.rightFraction &&
                    point.y.toDouble() in tile.topFraction..tile.bottomFraction
            }
        assertEquals(15, covering.tile.zoom)
        val expectedX = (MapProjection.lonToWorldX(37.6173) * (1 shl 15)).toInt()
        val expectedY = (MapProjection.latToWorldY(55.7558) * (1 shl 15)).toInt()
        assertEquals(expectedX, covering.tile.x)
        assertEquals(expectedY, covering.tile.y)
    }

    @Test
    fun `panning shifts the center in world coordinates`() {
        val camera = MapCamera(centerX = 0.5, centerY = 0.5, zoom = 4.0)

        val panned = MapProjection.panCamera(camera, dxPx = 256f, dyPx = 0f)

        assertTrue(panned.centerX < camera.centerX)
        assertEquals(camera.centerY, panned.centerY, 1e-6)
    }

    @Test
    fun `zooming keeps the focal point fixed and respects the zoom limits`() {
        val camera = MapCamera(centerX = 0.4, centerY = 0.6, zoom = 5.0)

        val zoomed =
            MapProjection.zoomCamera(
                camera,
                factor = 2f,
                focusXFraction = 0.5f,
                focusYFraction = 0.5f,
                widthPx = 800,
                heightPx = 800,
            )

        assertEquals(6.0, zoomed.zoom, 0.001)
        assertEquals(camera.centerX, zoomed.centerX, 1e-6)
        assertEquals(camera.centerY, zoomed.centerY, 1e-6)
        val clamped =
            MapProjection.zoomCamera(
                camera,
                factor = 1_000_000f,
                focusXFraction = 0.5f,
                focusYFraction = 0.5f,
                widthPx = 800,
                heightPx = 800,
            )
        assertEquals(MapProjection.MAX_ZOOM, clamped.zoom, 0.001)
    }

    @Test
    fun `route thumbnail fits a route into the unit square preserving aspect ratio`() {
        val route =
            listOf(
                RoutePoint(50.6500, 36.1800, 0L),
                RoutePoint(50.6500, 36.18156, 10_000L),
                RoutePoint(50.6510, 36.18156, 20_000L),
                RoutePoint(50.6510, 36.1800, 30_000L),
            )

        val thumbnail = MapProjection.routeThumbnail(route)

        assertEquals(4, thumbnail.size)
        thumbnail.forEach { point ->
            assertTrue(point.x in 0f..1f)
            assertTrue(point.y in 0f..1f)
        }
        val xs = thumbnail.map { it.x }
        val ys = thumbnail.map { it.y }
        assertEquals(0.76f, xs.max() - xs.min(), 0.02f)
        assertEquals(0.76f, ys.max() - ys.min(), 0.02f)
        assertEquals(0.5f, (xs.max() + xs.min()) / 2f, 0.01f)
        assertEquals(0.5f, (ys.max() + ys.min()) / 2f, 0.01f)
        assertTrue("North must point up", thumbnail[0].y > thumbnail[2].y)
    }

    @Test
    fun `gap between points is excluded from route length and starts a new map segment`() {
        val startLat = 50.6610
        val route =
            listOf(
                RoutePoint(startLat, 36.1830, 0L, 3f),
                RoutePoint(startLat + 0.0009, 36.1830, 2_000L, 3f),
                RoutePoint(startLat + 0.15, 36.1830, 1_465_000L, 3f),
                RoutePoint(startLat + 0.151, 36.1830, 1_467_000L, 3f),
            )

        val segments = RouteGeometry.splitSegments(route)
        val length = MapProjection.routeLengthMeters(route)
        val viewport =
            MapProjection.viewport(
                camera = MapProjection.fitRoute(route, widthPx = 600, heightPx = 800),
                route = route,
                widthPx = 600,
                heightPx = 800,
            )

        assertEquals(2, segments.size)
        assertEquals(211f, length, 15f)
        assertTrue(RouteGeometry.gapDurationMs(route) == 1_463_000L)
        assertTrue(viewport.routePoints[2].startsNewSegment)
        assertTrue(!viewport.routePoints[1].startsNewSegment)
    }

    @Test
    fun `route thumbnail is empty for degenerate and short routes`() {
        assertTrue(MapProjection.routeThumbnail(emptyList()).isEmpty())
        assertTrue(MapProjection.routeThumbnail(listOf(RoutePoint(50.65, 36.18, 0L))).isEmpty())
        assertTrue(
            MapProjection
                .routeThumbnail(
                    listOf(RoutePoint(50.65, 36.18, 0L), RoutePoint(50.65, 36.18, 10_000L)),
                ).isEmpty(),
        )
    }
}
