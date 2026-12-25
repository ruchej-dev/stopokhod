package com.stopokhod.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Versioned JSON exchange envelope: stable round-trip and tolerant decoding. */
class DataProtocolTest {
    @Test
    fun `bundle round trips through the codec`() {
        val bundle =
            DataBundle(
                exportedAtEpochMs = 1_700_000_000_000L,
                appVersion = "1.4.0 (5)",
                settings =
                    SettingsPayload(
                        goal = 10_000,
                        weightKg = 70f,
                        stepLengthCm = 71f,
                        sensitivity = 50,
                        appIcon = "WARM",
                        trackingPaused = false,
                        crashReportsOptOut = false,
                        analyticsOptIn = false,
                        appLanguage = "ENGLISH",
                        mapProvider = "OPEN_STREET_MAP",
                        routeDetail = "NORMAL",
                        routeCorrectionEnabled = true,
                        onboardingCompleted = true,
                        showEmptyDays = false,
                        healthConnectEnabled = false,
                    ),
                steps = listOf(StepDayPayload("2026-12-15", 8_587)),
                workouts =
                    listOf(
                        WorkoutPayload(
                            id = 6,
                            startedAtEpochMs = 1L,
                            endedAtEpochMs = 2L,
                            activeDurationMs = 3L,
                            steps = 4,
                            distanceMeters = 5f,
                            averageSpeedKmh = 6f,
                            maxSpeedKmh = 7f,
                            stepLengthCm = 71f,
                            kind = "FREE",
                            usesGpsDistance = true,
                            laps = emptyList(),
                            samples = emptyList(),
                            route = listOf(RoutePointPayload(50.66, 36.18, 0L, 3f)),
                            correctedRoute = listOf(RoutePointPayload(50.66, 36.18, 0L, 3f)),
                            routeCorrection = RouteCorrectionPayload(1, 1, 0, 0, 0),
                        ),
                    ),
            )

        val text = DataProtocolCodec.encode(bundle)
        assertTrue(text.contains("stopokhod.data"))
        assertTrue(text.contains("protocol"))
        assertTrue(text.contains("protocolVersion"))
        val decoded = DataProtocolCodec.decode(text).getOrThrow()
        assertEquals(bundle, decoded)
    }

    @Test
    fun `unknown fields from a newer app are ignored`() {
        val text = """{"protocol":"stopokhod.data","protocolVersion":1,"exportedAtEpochMs":5,"futureField":42}"""
        val decoded = DataProtocolCodec.decode(text).getOrNull()
        assertNotNull(decoded)
        assertEquals(5L, decoded?.exportedAtEpochMs)
    }

    @Test
    fun `malformed json is returned as a failure`() {
        assertTrue(DataProtocolCodec.decode("{not-json").isFailure)
    }

    @Test
    @Suppress("LongMethod")
    fun `stops motion aggregates and transport are additive protocol fields`() {
        val bundle =
            DataBundle(
                exportedAtEpochMs = 1L,
                workouts =
                    listOf(
                        WorkoutPayload(
                            id = 1,
                            startedAtEpochMs = 1L,
                            endedAtEpochMs = 2L,
                            activeDurationMs = 3L,
                            steps = 4,
                            distanceMeters = 5f,
                            averageSpeedKmh = 6f,
                            maxSpeedKmh = 7f,
                            stepLengthCm = 71f,
                            kind = "FREE",
                            usesGpsDistance = false,
                            stops =
                                listOf(
                                    WorkoutStopPayload(
                                        startElapsedMs = 10L,
                                        endElapsedMs = 200_000L,
                                        durationMs = 199_990L,
                                        steps = 50,
                                        distanceMeters = 35f,
                                        latitude = 55.0,
                                        longitude = 37.0,
                                        radiusMeters = 50f,
                                    ),
                                ),
                            routeTransport = "BIKE",
                            routeTransportConfidence = 0.8f,
                            motion =
                                WorkoutMotionPayload(
                                    averageMps2 = 1.1f,
                                    peakMps2 = 2.4f,
                                    peakCount = 9,
                                    lateralPeakMps2 = 0.7f,
                                    validated = true,
                                    confirmedDistanceMeters = 100f,
                                    unconfirmedDistanceMeters = 5f,
                                    confirmedGapMs = 20_000L,
                                    unconfirmedGapMs = 0L,
                                ),
                            laps = emptyList(),
                            samples =
                                listOf(
                                    WorkoutSamplePayload(
                                        elapsedMs = 5_000L,
                                        distanceMeters = 5f,
                                        speedKmh = 4f,
                                        steps = 10,
                                        motionMps2 = 1.1f,
                                        peakMotionMps2 = 2.4f,
                                        motionPeakCount = 2,
                                        lateralPeakMps2 = 0.4f,
                                        motionSampleCount = 50,
                                    ),
                                ),
                            route =
                                listOf(
                                    RoutePointPayload(
                                        latitude = 55.0,
                                        longitude = 37.0,
                                        elapsedMs = 0L,
                                        accuracyMeters = 3f,
                                        motionConfirmed = false,
                                        motionConfidence = 0.7f,
                                    ),
                                ),
                        ),
                    ),
            )

        val decoded = DataProtocolCodec.decode(DataProtocolCodec.encode(bundle)).getOrThrow()

        assertEquals(bundle, decoded)
        val workout = decoded.workouts?.single()
        assertEquals(1, workout?.stops?.size)
        assertEquals("BIKE", workout?.routeTransport)
        assertEquals(true, workout?.motion?.validated)
        assertEquals(false, workout?.route?.single()?.motionConfirmed)
    }
}
