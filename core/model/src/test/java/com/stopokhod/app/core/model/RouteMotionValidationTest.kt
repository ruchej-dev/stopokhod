package com.stopokhod.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** R8.1: accelerometer validation of moving GPS segments and missing-GPS gaps. */
class RouteMotionValidationTest {
    private val baseLat = 50.6610
    private val metersPerDegreeLat = 110_540.0

    private fun movingRoute(
        points: Int = 7,
        stepMeters: Double = 10.0,
        stepMs: Long = 5_000L,
    ) = (0 until points).map { index ->
        RoutePoint(
            latitude = baseLat + index * stepMeters / metersPerDegreeLat,
            longitude = 36.1830,
            elapsedMs = index * stepMs,
            accuracyMeters = 3f,
        )
    }

    private fun samples(
        untilMs: Long,
        motion: Float,
        stepMs: Long = 5_000L,
    ) = (0..untilMs step stepMs).map { elapsed ->
        WorkoutSample(
            elapsedMs = elapsed,
            distanceMeters = 0f,
            speedKmh = 5f,
            steps = (elapsed / 1000).toInt(),
            motionMps2 = motion,
            peakMotionMps2 = motion + 0.5f,
            motionPeakCount = 2,
            motionSampleCount = 50,
        )
    }

    @Test
    fun `walking route is confirmed by active motion`() {
        val route = movingRoute()
        val assessment =
            RouteMotionValidation.analyze(route, samples(30_000L, motion = 1.4f))

        assertTrue(assessment.validated)
        assertTrue(assessment.confirmedDistanceMeters > 50f)
        assertEquals(0f, assessment.unconfirmedDistanceMeters, 0.001f)
        assertTrue(assessment.pointVerification.drop(1).all { it == MotionVerification.CONFIRMED })
        val flagged = RouteMotionValidation.applyToRoute(route, assessment)
        assertEquals(route.size, flagged.size)
        assertTrue(flagged.drop(1).all { it.motionConfirmed == true && it.motionConfidence != null })
    }

    @Test
    fun `gps movement while accelerometer shows rest is unconfirmed but points stay`() {
        val route = movingRoute()
        val assessment =
            RouteMotionValidation.analyze(route, samples(30_000L, motion = 0.05f))

        assertTrue(assessment.validated)
        assertTrue(assessment.unconfirmedDistanceMeters > 50f)
        assertEquals(0f, assessment.confirmedDistanceMeters, 0.001f)
        val flagged = RouteMotionValidation.applyToRoute(route, assessment)
        assertEquals(route.size, flagged.size)
        assertTrue(flagged.drop(1).all { it.motionConfirmed == false })
    }

    @Test
    fun `car speed with vehicle motion is confirmed`() {
        val route = movingRoute(points = 7, stepMeters = 75.0, stepMs = 5_000L)
        val assessment =
            RouteMotionValidation.analyze(route, samples(30_000L, motion = 1.1f))

        assertTrue(assessment.confirmedDistanceMeters > 400f)
        assertEquals(0f, assessment.unconfirmedDistanceMeters, 0.001f)
    }

    @Test
    fun `missing gps gap is confirmed when motion happened inside it`() {
        val route =
            listOf(
                RoutePoint(baseLat, 36.1830, 0L, 3f),
                RoutePoint(baseLat + 0.0001, 36.1830, 5_000L, 3f),
                RoutePoint(baseLat + 0.05, 36.1830, 305_000L, 3f),
                RoutePoint(baseLat + 0.0501, 36.1830, 310_000L, 3f),
            )
        val samples =
            samples(310_000L, motion = 0.05f).map { sample ->
                if (sample.elapsedMs in 10_000L..300_000L) sample.copy(motionMps2 = 1.3f) else sample
            }

        val assessment = RouteMotionValidation.analyze(route, samples)

        assertEquals(1, assessment.gapEvidence.size)
        assertEquals(MotionVerification.CONFIRMED, assessment.gapEvidence.single().verification)
        assertTrue(assessment.confirmedGapMs >= 295_000L)
        assertEquals(0L, assessment.unconfirmedGapMs)
    }

    @Test
    fun `missing gps gap with rest inside is not confirmed as movement`() {
        val route =
            listOf(
                RoutePoint(baseLat, 36.1830, 0L, 3f),
                RoutePoint(baseLat + 0.05, 36.1830, 300_000L, 3f),
                RoutePoint(baseLat + 0.0501, 36.1830, 305_000L, 3f),
            )

        val assessment = RouteMotionValidation.analyze(route, samples(305_000L, motion = 0.05f))

        assertEquals(1, assessment.gapEvidence.size)
        assertEquals(MotionVerification.UNCONFIRMED, assessment.gapEvidence.single().verification)
        assertTrue(assessment.unconfirmedGapMs >= 295_000L)
    }

    @Test
    fun `legacy session without motion samples is not marked unconfirmed`() {
        val route = movingRoute()
        val assessment = RouteMotionValidation.analyze(route, emptyList())

        assertFalse(assessment.validated)
        assertTrue(assessment.confirmedDistanceMeters > 50f)
        assertTrue(assessment.pointVerification.all { it == MotionVerification.CONFIRMED })
        assertTrue(RouteMotionValidation.applyToRoute(route, assessment).all { it.motionConfirmed == null })
    }
}
