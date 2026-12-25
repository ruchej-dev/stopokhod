package com.stopokhod.app.core.model

import kotlin.math.abs

/** How strongly accelerometer motion supports a GPS segment or a missing-GPS gap. */
enum class MotionVerification {
    CONFIRMED,
    UNCONFIRMED,
    UNKNOWN,
}

/** Tunable thresholds of accelerometer validation of a recorded GPS route (R8.1). */
data class RouteMotionConfig(
    /** Time window around a GPS segment midpoint used to average motion samples. */
    val windowMs: Long = 15_000L,
    /** Motion RMS at or below this value is treated as rest. */
    val restThresholdMps2: Float = 0.35f,
    /** Motion RMS at or above this value confirms real movement. */
    val activeThresholdMps2: Float = 0.70f,
    /** Minimum GPS speed (km/h) of a segment that must be supported by motion. */
    val minGpsMovingSpeedKmh: Float = 2.5f,
)

/** Evidence for one missing-GPS gap: was there real movement while GPS was silent? */
data class GapMotionEvidence(
    val startElapsedMs: Long,
    val endElapsedMs: Long,
    val verification: MotionVerification,
    val confidence: Float,
)

/** Result of comparing a recorded route with accelerometer motion samples. */
data class RouteMotionAssessment(
    /** False when the session has no accelerometer samples at all (older recordings). */
    val validated: Boolean,
    val pointVerification: List<MotionVerification>,
    val pointConfidence: List<Float?>,
    val gapEvidence: List<GapMotionEvidence>,
    val confirmedDistanceMeters: Float,
    val unconfirmedDistanceMeters: Float,
    val unknownDistanceMeters: Float,
    val confirmedGapMs: Long,
    val unconfirmedGapMs: Long,
)

/**
 * Pure validation of recorded GPS movement against accelerometer motion (R8.1).
 *
 * A GPS segment that claims movement while the accelerometer reports rest is marked
 * [MotionVerification.UNCONFIRMED] ("ghost" movement) and is excluded from reliable distance.
 * A missing-GPS gap is marked [MotionVerification.CONFIRMED] when motion occurred inside it.
 * Raw route points are never deleted; flags and confidence are attached to them.
 */
object RouteMotionValidation {
    @Suppress("CyclomaticComplexMethod", "LongMethod", "LoopWithTooManyJumpStatements")
    fun analyze(
        route: List<RoutePoint>,
        samples: List<WorkoutSample>,
        config: RouteMotionConfig = RouteMotionConfig(),
    ): RouteMotionAssessment {
        val evidenceSamples = samples.filter { it.motionSampleCount > 0 || it.motionMps2 > 0f }
        val validated = evidenceSamples.isNotEmpty()
        if (route.isEmpty()) {
            return RouteMotionAssessment(
                validated = validated,
                pointVerification = emptyList(),
                pointConfidence = emptyList(),
                gapEvidence = emptyList(),
                confirmedDistanceMeters = 0f,
                unconfirmedDistanceMeters = 0f,
                unknownDistanceMeters = 0f,
                confirmedGapMs = 0L,
                unconfirmedGapMs = 0L,
            )
        }
        val verification = MutableList(route.size) { MotionVerification.UNKNOWN }
        val confidence = MutableList<Float?>(route.size) { null }
        if (!validated) {
            for (index in verification.indices) verification[index] = MotionVerification.CONFIRMED
        }
        val gaps = mutableListOf<GapMotionEvidence>()
        var confirmed = 0.0
        var unconfirmed = 0.0
        var unknown = 0.0
        var confirmedGapMs = 0L
        var unconfirmedGapMs = 0L
        for (index in 1 until route.size) {
            val previous = route[index - 1]
            val current = route[index]
            val distance = RouteGeometry.stepMeters(previous, current).toFloat()
            if (RouteGeometry.isGap(previous, current)) {
                val gapEvidence = evaluateGap(previous, current, evidenceSamples, config)
                gaps += gapEvidence
                verification[index] = gapEvidence.verification
                confidence[index] = gapEvidence.confidence
                if (gapEvidence.verification == MotionVerification.CONFIRMED) {
                    confirmedGapMs += (current.elapsedMs - previous.elapsedMs).coerceAtLeast(0L)
                } else if (gapEvidence.verification == MotionVerification.UNCONFIRMED) {
                    unconfirmedGapMs += (current.elapsedMs - previous.elapsedMs).coerceAtLeast(0L)
                }
                continue
            }
            if (!validated) {
                confirmed += distance
                continue
            }
            val elapsedSpan = (current.elapsedMs - previous.elapsedMs).coerceAtLeast(1L)
            val gpsSpeedMps = distance / (elapsedSpan / 1000f)
            val moving = gpsSpeedMps * 3.6f >= config.minGpsMovingSpeedKmh
            val midpoint = previous.elapsedMs + elapsedSpan / 2
            val sampleEvidence = evidenceAround(evidenceSamples, midpoint, config)
            val result = sampleEvidence?.verification ?: MotionVerification.UNKNOWN
            when {
                moving -> {
                    verification[index] = result
                    confidence[index] = sampleEvidence?.confidence
                    when (result) {
                        MotionVerification.CONFIRMED -> confirmed += distance
                        MotionVerification.UNCONFIRMED -> unconfirmed += distance
                        MotionVerification.UNKNOWN -> unknown += distance
                    }
                }

                else -> {
                    // A stationary/slow GPS segment is consistent with rest and never exceeds a
                    // tenth of a metre per metre; keep it in the confirmed distance.
                    verification[index] = MotionVerification.CONFIRMED
                    confidence[index] = sampleEvidence?.confidence ?: 1f
                    confirmed += distance
                }
            }
        }
        return RouteMotionAssessment(
            validated = validated,
            pointVerification = verification,
            pointConfidence = confidence,
            gapEvidence = gaps,
            confirmedDistanceMeters = confirmed.toFloat(),
            unconfirmedDistanceMeters = unconfirmed.toFloat(),
            unknownDistanceMeters = unknown.toFloat(),
            confirmedGapMs = confirmedGapMs,
            unconfirmedGapMs = unconfirmedGapMs,
        )
    }

    /** Copies the assessment flags onto the raw points without dropping any point. */
    fun applyToRoute(
        route: List<RoutePoint>,
        assessment: RouteMotionAssessment,
    ): List<RoutePoint> =
        route.mapIndexed { index, point ->
            val verification = assessment.pointVerification.getOrNull(index) ?: MotionVerification.UNKNOWN
            point.copy(
                motionConfirmed =
                    when {
                        !assessment.validated -> null
                        verification == MotionVerification.CONFIRMED -> true
                        verification == MotionVerification.UNCONFIRMED -> false
                        else -> null
                    },
                motionConfidence = if (assessment.validated) assessment.pointConfidence.getOrNull(index) else null,
            )
        }

    private data class Evidence(
        val verification: MotionVerification,
        val confidence: Float,
    )

    private fun evidenceAround(
        samples: List<WorkoutSample>,
        midpointMs: Long,
        config: RouteMotionConfig,
    ): Evidence? {
        val half = config.windowMs / 2
        val relevant = samples.filter { abs(it.elapsedMs - midpointMs) <= half }
        return classify(relevant, config)
    }

    private fun evaluateGap(
        previous: RoutePoint,
        current: RoutePoint,
        samples: List<WorkoutSample>,
        config: RouteMotionConfig,
    ): GapMotionEvidence {
        val relevant =
            samples.filter {
                it.elapsedMs > previous.elapsedMs && it.elapsedMs <= current.elapsedMs
            }
        val evidence = classify(relevant, config, confirmOnAnyActive = true)
        return GapMotionEvidence(
            startElapsedMs = previous.elapsedMs,
            endElapsedMs = current.elapsedMs,
            verification = evidence?.verification ?: MotionVerification.UNKNOWN,
            confidence = evidence?.confidence ?: 0f,
        )
    }

    private fun classify(
        samples: List<WorkoutSample>,
        config: RouteMotionConfig,
        confirmOnAnyActive: Boolean = false,
    ): Evidence? {
        if (samples.isEmpty()) return null
        val totalWeight = samples.sumOf { it.motionSampleCount.coerceAtLeast(1) }
        val mean =
            samples.sumOf { sample ->
                sample.motionMps2.toDouble() * sample.motionSampleCount.coerceAtLeast(1)
            } / totalWeight
        if (confirmOnAnyActive) {
            val activeWeight =
                samples
                    .filter {
                        it.motionMps2 >= config.activeThresholdMps2
                    }.sumOf { it.motionSampleCount.coerceAtLeast(1) }
            if (activeWeight > 0) {
                return Evidence(
                    MotionVerification.CONFIRMED,
                    (activeWeight.toDouble() / totalWeight).toFloat().coerceIn(0f, 1f),
                )
            }
        }
        val range = (config.activeThresholdMps2 - config.restThresholdMps2).coerceAtLeast(0.01f)
        return when {
            mean >= config.activeThresholdMps2 -> {
                Evidence(
                    MotionVerification.CONFIRMED,
                    (((mean - config.restThresholdMps2) / range).toFloat()).coerceIn(0f, 1f),
                )
            }

            mean <= config.restThresholdMps2 -> {
                Evidence(
                    MotionVerification.UNCONFIRMED,
                    (((config.activeThresholdMps2 - mean) / range).toFloat()).coerceIn(0f, 1f),
                )
            }

            else -> {
                Evidence(MotionVerification.UNKNOWN, 0.5f)
            }
        }
    }
}
