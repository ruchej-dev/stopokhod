package com.stopokhod.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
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
    fun `a car route at highway speed is preserved`() {
        val startLat = 50.6610
        val startLon = 36.1830
        val metersPerDegreeLat = 110_540.0
        val metersPerDegreeLon = 111_320.0 * cos(Math.toRadians(startLat))
        val speedMps = 25.0 // 90 km/h
        val route =
            (0..60).map { index ->
                val metersNorth = index * speedMps * 2.0 // one fix every 2 s
                val metersEast = index * 6.0
                RoutePoint(
                    latitude = startLat + metersNorth / metersPerDegreeLat,
                    longitude = startLon + metersEast / metersPerDegreeLon,
                    elapsedMs = index * 2_000L,
                    accuracyMeters = 3f,
                )
            }

        val result = RouteCorrection.correct(route)

        assertEquals(route.size, result.route.size)
        assertEquals(0, result.rejectedSpeed)
        assertEquals(0, result.rejectedInnovation)
        val speedKmh = RouteCorrection.maxSpeedKmh(result.route)
        assertTrue("Expected highway speed, was $speedKmh km/h", speedKmh in 85.0..95.0)

        val gate = RouteCorrection.OnlineGate()
        assertTrue(route.all(gate::accept))
    }

    @Test
    fun `a car route with acceleration, a turn and a stop is preserved`() {
        val startLat = 50.6610
        val startLon = 36.1830
        val metersPerDegreeLat = 110_540.0
        val metersPerDegreeLon = 111_320.0 * cos(Math.toRadians(startLat))
        var north = 0.0
        var east = 0.0
        var headingRad = 0.0 // north
        val route = mutableListOf<RoutePoint>()
        for (index in 0..100) {
            val t = index * 2.0
            // Accelerate to 25 m/s (90 km/h), cruise, then brake to a stop.
            val speed =
                when {
                    t < 10.0 -> 2.5 * t
                    t < 60.0 -> 25.0
                    t < 70.0 -> 25.0 - 2.5 * (t - 60.0)
                    else -> 0.0
                }
            if (index > 0) {
                if (t in 20.0..32.0) headingRad += Math.toRadians(90.0) / 6.0
                val step = speed * 2.0
                north += step * Math.cos(headingRad)
                east += step * Math.sin(headingRad)
            }
            route +=
                RoutePoint(
                    latitude = startLat + north / metersPerDegreeLat,
                    longitude = startLon + east / metersPerDegreeLon,
                    elapsedMs = index * 2_000L,
                    accuracyMeters = 3f,
                )
        }

        val result = RouteCorrection.correct(route)

        assertEquals(0, result.rejectedSpeed)
        assertTrue(
            "Innovation gate dropped ${result.rejectedInnovation} points of a car route",
            result.rejectedInnovation <= 2,
        )
        assertTrue(
            "Expected most of the car route, got ${result.route.size} of ${route.size}",
            result.route.size >= route.size - 2,
        )
        val length = MapProjection.routeLengthMeters(result.route)
        val expected = MapProjection.routeLengthMeters(route)
        assertTrue(
            "Smoothed length $length m differed from $expected m",
            abs(length - expected) / expected < 0.03f,
        )
    }

    @Test
    fun `a very fast straight car route is preserved without a speed cap`() {
        val startLat = 50.6610
        val startLon = 36.1830
        val metersPerDegreeLat = 110_540.0
        val metersPerDegreeLon = 111_320.0 * cos(Math.toRadians(startLat))
        val speedMps = 44.44 // 160 km/h
        val route =
            (0..40).map { index ->
                RoutePoint(
                    latitude = startLat + index * speedMps * 2.0 / metersPerDegreeLat,
                    longitude = startLon + index * 1.0 / metersPerDegreeLon,
                    elapsedMs = index * 2_000L,
                    accuracyMeters = 3f,
                )
            }

        val result = RouteCorrection.correct(route)

        assertEquals(route.size, result.route.size)
        assertEquals(0, result.rejectedSpeed)
        val speedKmh = RouteCorrection.maxSpeedKmh(result.route)
        assertTrue("Expected ~160 km/h, was $speedKmh km/h", speedKmh in 150.0..170.0)
    }

    @Test
    fun `a sharp sideways jump at vehicle speed is rejected`() {
        val startLat = 50.6610
        val startLon = 36.1830
        val metersPerDegreeLat = 110_540.0
        val metersPerDegreeLon = 111_320.0 * cos(Math.toRadians(startLat))
        val speedMps = 25.0 // 90 km/h
        val route =
            (0..20)
                .map { index ->
                    RoutePoint(
                        latitude = startLat + index * speedMps * 2.0 / metersPerDegreeLat,
                        longitude = startLon,
                        elapsedMs = index * 2_000L,
                        accuracyMeters = 3f,
                    )
                }.toMutableList()
        route[10] =
            route[10].copy(longitude = route[10].longitude + 40.0 / metersPerDegreeLon)

        val result = RouteCorrection.correct(route)

        assertEquals(route.size - 1, result.route.size)
        assertEquals(1, result.rejectedSpeed)
    }

    @Test
    fun `missing GPS gap is not counted as route length`() {
        val startLat = 50.6610
        val startLon = 36.1830
        val metersPerDegreeLat = 110_540.0
        val route =
            listOf(
                RoutePoint(startLat, startLon, 0L, 3f),
                RoutePoint(startLat + 100.0 / metersPerDegreeLat, startLon, 2_000L, 3f),
                RoutePoint(startLat + 16_000.0 / metersPerDegreeLat, startLon, 1_465_000L, 3f),
                RoutePoint(startLat + 16_100.0 / metersPerDegreeLat, startLon, 1_467_000L, 3f),
            )

        val corrected = RouteCorrection.correct(route).route
        val segments = RouteGeometry.splitSegments(corrected)

        assertEquals(2, segments.size)
        assertEquals(200.0f, MapProjection.routeLengthMeters(corrected), 25f)
        assertEquals(1_463_000L, RouteGeometry.gapDurationMs(corrected))
    }

    @Test
    fun `too few points are returned unchanged`() {
        val single = listOf(RoutePoint(50.66, 36.18, 0L, 4f))
        assertEquals(single, RouteCorrection.correctRoute(single))
        assertEquals(emptyList<RoutePoint>(), RouteCorrection.correctRoute(emptyList()))
    }

    @Test
    fun `coarse but coherent city track is not collapsed to one point`() {
        val startLat = 50.6610
        val startLon = 36.1830
        val metersPerDegreeLat = 110_540.0
        val metersPerDegreeLon = 111_320.0 * cos(Math.toRadians(startLat))
        val accuracies = listOf(35f, 60f, 90f, 120f)
        val route =
            (0..19)
                .map { index ->
                    RoutePoint(
                        latitude = startLat + index * 30.0 / metersPerDegreeLat,
                        longitude = startLon + index * 8.0 / metersPerDegreeLon,
                        elapsedMs = index * 20_000L,
                        accuracyMeters = accuracies[index % accuracies.size],
                    )
                }.toMutableList()
        route[6] = route[6].copy(latitude = route[6].latitude + 0.05, accuracyMeters = 900f)
        route[13] = route[13].copy(longitude = route[13].longitude + 0.08, accuracyMeters = 4_500f)

        assertTrue(RouteCorrection.accuracyLimit(route) > 20.0)
        val result = RouteCorrection.correct(route)

        assertEquals(2, result.rejectedAccuracy)
        assertEquals(18, result.acceptedPoints)
        assertEquals(18, result.route.size)
        assertTrue(
            "Expected a non-zero route length, got ${MapProjection.routeLengthMeters(result.route)} m",
            MapProjection.routeLengthMeters(result.route) > 400f,
        )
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
