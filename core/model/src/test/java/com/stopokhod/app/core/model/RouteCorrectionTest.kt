package com.stopokhod.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos

/** GPS route correction: accuracy/speed gates, Kalman/RTS smoothing and speed sanity. */
class RouteCorrectionTest {
    private fun walkingRoute(): List<RoutePoint> {
        val startLat = 50.6610
        val startLon = 36.1830
        val metersPerDegreeLat = 110_540.0
        val metersPerDegreeLon = 111_320.0 * cos(Math.toRadians(startLat))
        return (0..40).map { index ->
            val metersNorth = index * 5.2 // ~1.3 m/s walking, one point every 4 s
            val metersEast = index * 1.5
            RoutePoint(
                latitude = startLat + metersNorth / metersPerDegreeLat,
                longitude = startLon + metersEast / metersPerDegreeLon,
                elapsedMs = index * 4_000L,
                accuracyMeters = 3f,
            )
        }
    }

    @Test
    fun `a clean walking route is preserved without rejections`() {
        val route = walkingRoute()
        val result = RouteCorrection.correct(route)

        assertEquals(route.size, result.route.size)
        assertEquals(0, result.rejectedAccuracy)
        assertEquals(0, result.rejectedSpeed)
        assertEquals(0, result.rejectedInnovation)
        assertTrue(RouteCorrection.maxSpeedKmh(result.route) < 8.0)
    }

    @Test
    fun `poor accuracy and physically impossible jumps are rejected`() {
        val route = walkingRoute().toMutableList()
        route[5] = route[5].copy(accuracyMeters = 65f)
        route[10] = route[10].copy(latitude = route[10].latitude + 0.002) // ~220 m in 4 s
        route[15] = route[15].copy(accuracyMeters = 25f)

        val result = RouteCorrection.correct(route)

        assertEquals(route.size, result.inputPoints)
        assertEquals(2, result.rejectedAccuracy)
        assertEquals(1, result.rejectedSpeed)
        assertTrue(result.route.size < route.size)
        assertTrue(RouteCorrection.maxSpeedKmh(result.route) < 8.0)
    }

    @Test
    fun `the online gate rejects a sudden jump and accepts normal walking`() {
        val route = walkingRoute()
        val gate = RouteCorrection.OnlineGate()

        assertTrue(gate.accept(route[0]))
        assertTrue(gate.accept(route[1]))
        assertFalse(gate.accept(route[1].copy(latitude = route[1].latitude + 0.002, elapsedMs = 8_000L)))
        assertTrue(gate.accept(route[2]))
    }

    @Test
    fun `a spike does not distort the smoothed path`() {
        val route = walkingRoute().toMutableList()
        val spike = route[20].copy(latitude = route[20].latitude + 0.0015, accuracyMeters = 6f)
        route[20] = spike

        val result = RouteCorrection.correct(route)

        assertEquals(route.size - 1, result.route.size)
        val maxShift =
            result.route.zip(route.filterIndexed { index, _ -> index != 20 }).maxOf { (corrected, original) ->
                MapProjection.distanceMeters(
                    corrected.latitude,
                    corrected.longitude,
                    original.latitude,
                    original.longitude,
                )
            }
        assertTrue("Smoothing shifted the path by $maxShift m", maxShift < 3.0)
    }

    @Test
    fun `too few points are returned unchanged`() {
        val single = listOf(RoutePoint(50.66, 36.18, 0L, 4f))
        assertEquals(single, RouteCorrection.correctRoute(single))
        assertEquals(emptyList<RoutePoint>(), RouteCorrection.correctRoute(emptyList()))
    }

    @Test
    fun `max speed is reported in kilometres per hour`() {
        val route =
            listOf(
                RoutePoint(50.6610, 36.1830, 0L, 3f),
                RoutePoint(50.6611, 36.1830, 10_000L, 3f), // ~11 m in 10 s = 4 km/h
            )
        val speed = RouteCorrection.maxSpeedKmh(route)
        assertTrue(speed in 3.5..4.5)
    }
}
