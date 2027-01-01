package com.stopokhod.app.core.model

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sqrt

/** Tunable limits of the GPS route correction pipeline. */
data class RouteCorrectionConfig(
    /** Fixes with reported horizontal accuracy worse than this are discarded on clean tracks. */
    val maxAccuracyMeters: Double = 20.0,
    /**
     * Lower bound of reliable fixes that keeps [maxAccuracyMeters] strict. When a track has fewer
     * reliable fixes than this (for example network-only location in a car), the accuracy gate
     * relaxes up to [maxAdaptiveAccuracyMeters] based on the track's median accuracy instead of
     * collapsing the whole route to a single point.
     */
    val minReliablePoints: Int = 3,
    /** Multiplier applied to the median accuracy when the adaptive fallback gate is active. */
    val adaptiveAccuracyFactor: Double = 1.5,
    /** Hard upper bound of the fallback accuracy gate, in metres. */
    val maxAdaptiveAccuracyMeters: Double = 150.0,
    /**
     * Upper bound of plausible acceleration (m/s²). Outliers are detected by a sudden change of
     * velocity (a sideways jump or a sharp turn at high speed), not by an absolute speed cap, so
     * walking, cycling and driving tracks use the same filter.
     */
    val maxAccelerationMps2: Double = 9.0,
    /** Upper bound of the lateral (perpendicular) share of that acceleration. */
    val maxLateralAccelerationMps2: Double = 6.0,
    /** Window used to sanity-check the first segment when no previous velocity is known yet. */
    val initialAccelerationWindowSeconds: Double = 6.0,
    /** Short intervals are normalized to this window so sub-second jitter is not amplified. */
    val minSpeedWindowSeconds: Double = 1.0,
    /** Measurement noise floor: reported accuracy is optimistic on cheap GNSS receivers. */
    val minAccuracySigmaMeters: Double = 2.5,
    /** White-acceleration process noise of the constant-velocity Kalman model. */
    val accelerationSigmaMps2: Double = 1.2,
    /** Chi-square gate (2 degrees of freedom) that rejects points far from the prediction. */
    val innovationGate: Double = 16.0,
)

/** Outcome of [RouteCorrection.correct]: the cleaned track plus why raw points were dropped. */
data class RouteCorrectionResult(
    val route: List<RoutePoint>,
    val inputPoints: Int,
    val acceptedPoints: Int,
    val rejectedAccuracy: Int,
    /** Points rejected by the kinematic plausibility gate (sharp acceleration/turn jump). */
    val rejectedSpeed: Int,
    val rejectedInnovation: Int,
)

/**
 * Pure GPS route correction for recorded tracks.
 *
 * The pipeline starts with a hard accuracy gate and a kinematic gate (a sudden change of
 * velocity/heading above [RouteCorrectionConfig.maxAccelerationMps2], no absolute speed cap),
 * then runs a constant-velocity Kalman filter
 * with a Mahalanobis innovation gate and a Rauch-Tung-Striebel backward smoother. The result is
 * a jitter-free, physically plausible track that preserves the accepted timestamps.
 *
 * It is used both while recording (the online gate rejects spikes before they reach distance,
 * speed and storage) and for already saved routes when the correction setting is enabled.
 */
@Suppress("TooManyFunctions")
object RouteCorrection {
    private const val MATRIX_SIZE = 4
    private const val METERS_PER_DEGREE_LAT = 110_540.0
    private const val METERS_PER_DEGREE_LON = 111_320.0
    private const val MIN_SIGMA_VELOCITY = 5.0
    private const val INITIAL_POSITION_VARIANCE = 4.0
    private const val INITIAL_VELOCITY_VARIANCE = 25.0
    private const val MIN_HEADING_SPEED_MPS = 0.5
    private const val ZERO_THRESHOLD = 1e-12

    /** A single accepted point for the Kalman model. */
    private data class Fix(
        val point: RoutePoint,
        val x: Double,
        val y: Double,
    )

    /** Forward Kalman pass arrays kept for the RTS backward smoother. */
    private class SmootherHistory(
        val filtered: MutableList<DoubleArray> = mutableListOf(),
        val filteredCov: MutableList<Array<DoubleArray>> = mutableListOf(),
        val predicted: MutableList<DoubleArray> = mutableListOf(),
        val predictedCov: MutableList<Array<DoubleArray>> = mutableListOf(),
        val transitions: MutableList<Array<DoubleArray>> = mutableListOf(),
    )

    /**
     * Checks whether [candidate] can follow [previous] (and [beforePrevious]) without a sharp
     * jump in velocity. Used online by the workout session before a point reaches distance or
     * storage.
     */
    @Suppress("ReturnCount")
    fun isPlausible(
        beforePrevious: RoutePoint?,
        previous: RoutePoint?,
        candidate: RoutePoint,
        config: RouteCorrectionConfig = RouteCorrectionConfig(),
    ): Boolean {
        val validCoordinates = candidate.latitude.isFinite() && candidate.longitude.isFinite()
        val accuracyOk = candidate.accuracyMeters.toDouble() <= config.maxAccuracyMeters
        if (!validCoordinates || !accuracyOk) return false
        if (previous == null) return true
        // A missing-GPS gap is handled as a segment break, not as a kinematic jump.
        if (RouteGeometry.isGap(previous, candidate)) return true
        val dtSeconds = (candidate.elapsedMs - previous.elapsedMs) / 1000.0
        if (dtSeconds <= 0.0) return false
        val (east, north) = offsetMeters(previous, candidate)
        val distance = sqrt(east * east + north * north)
        if (beforePrevious == null) {
            val window = max(dtSeconds, config.initialAccelerationWindowSeconds)
            val speed = distance / max(dtSeconds, config.minSpeedWindowSeconds)
            return speed / window <= config.maxAccelerationMps2
        }
        val dtPrevious = (previous.elapsedMs - beforePrevious.elapsedMs) / 1000.0
        if (dtPrevious <= 0.0) return false
        val (previousEast, previousNorth) = offsetMeters(beforePrevious, previous)
        val previousWindow = max(dtPrevious, config.minSpeedWindowSeconds)
        val currentWindow = max(dtSeconds, config.minSpeedWindowSeconds)
        val vx1 = previousEast / previousWindow
        val vy1 = previousNorth / previousWindow
        val vx2 = east / currentWindow
        val vy2 = north / currentWindow
        val dvx = vx2 - vx1
        val dvy = vy2 - vy1
        val accelSeconds = max((dtPrevious + dtSeconds) / 2.0, config.minSpeedWindowSeconds)
        val acceleration = sqrt(dvx * dvx + dvy * dvy) / accelSeconds
        if (acceleration > config.maxAccelerationMps2) return false
        val speed1 = sqrt(vx1 * vx1 + vy1 * vy1)
        if (speed1 > MIN_HEADING_SPEED_MPS) {
            val ux = vx1 / speed1
            val uy = vy1 / speed1
            val perpendicular = abs(dvx * -uy + dvy * ux)
            if (perpendicular / accelSeconds > config.maxLateralAccelerationMps2) return false
        }
        return true
    }

    private fun offsetMeters(
        from: RoutePoint,
        to: RoutePoint,
    ): Pair<Double, Double> {
        val north = (to.latitude - from.latitude) * METERS_PER_DEGREE_LAT
        val east =
            (to.longitude - from.longitude) *
                METERS_PER_DEGREE_LON *
                cos(Math.toRadians(from.latitude))
        return east to north
    }

    /** Stateful online filter that keeps the last two accepted points and applies [isPlausible]. */
    class OnlineGate(
        private val config: RouteCorrectionConfig = RouteCorrectionConfig(),
    ) {
        private var beforeLastAccepted: RoutePoint? = null
        private var lastAccepted: RoutePoint? = null

        /** Returns true when the point is plausible and becomes the new reference. */
        fun accept(point: RoutePoint): Boolean {
            if (!isPlausible(beforeLastAccepted, lastAccepted, point, config)) return false
            beforeLastAccepted = lastAccepted
            lastAccepted = point
            return true
        }

        fun reset() {
            beforeLastAccepted = null
            lastAccepted = null
        }
    }

    /**
     * Effective accuracy limit for a recorded track.
     *
     * Clean tracks keep the strict [RouteCorrectionConfig.maxAccuracyMeters] gate. Tracks with
     * fewer than [RouteCorrectionConfig.minReliablePoints] reliable fixes fall back to a limit
     * derived from their median accuracy, capped by `maxAdaptiveAccuracyMeters`, so coarse
     * city/network fixes are not rejected wholesale while extreme outliers still are.
     */
    fun accuracyLimit(
        route: List<RoutePoint>,
        config: RouteCorrectionConfig = RouteCorrectionConfig(),
    ): Double {
        val finite =
            route.filter { point ->
                point.latitude.isFinite() &&
                    point.longitude.isFinite() &&
                    point.accuracyMeters.isFinite() &&
                    point.accuracyMeters >= 0f
            }
        val reliable = finite.count { it.accuracyMeters.toDouble() <= config.maxAccuracyMeters }
        if (reliable >= config.minReliablePoints || finite.isEmpty()) return config.maxAccuracyMeters
        val accuracies = finite.map { it.accuracyMeters.toDouble() }.sorted()
        val median =
            if (accuracies.size % 2 == 1) {
                accuracies[accuracies.size / 2]
            } else {
                (accuracies[accuracies.size / 2 - 1] + accuracies[accuracies.size / 2]) / 2.0
            }
        val upper = max(config.maxAccuracyMeters, config.maxAdaptiveAccuracyMeters)
        return (median * config.adaptiveAccuracyFactor).coerceIn(config.maxAccuracyMeters, upper)
    }

    /** Corrects a recorded [route] and reports the rejection counters. */
    fun correct(
        route: List<RoutePoint>,
        config: RouteCorrectionConfig = RouteCorrectionConfig(),
    ): RouteCorrectionResult {
        val effectiveConfig =
            config.copy(maxAccuracyMeters = accuracyLimit(route, config))
        var rejectedAccuracy = 0
        val accurate = ArrayList<RoutePoint>(route.size)
        route.forEach { point ->
            when {
                !point.latitude.isFinite() || !point.longitude.isFinite() -> rejectedAccuracy++
                point.accuracyMeters.toDouble() > effectiveConfig.maxAccuracyMeters -> rejectedAccuracy++
                else -> accurate += point
            }
        }
        var rejectedSpeed = 0
        var acceptedPoints = 0
        var rejectedInnovation = 0
        val corrected = mutableListOf<RoutePoint>()
        RouteGeometry.splitSegments(accurate).forEach { segment ->
            val accepted = mutableListOf<RoutePoint>()
            segment.forEach { point ->
                val beforePrevious = accepted.getOrNull(accepted.size - 2)
                val previous = accepted.lastOrNull()
                if (!isPlausible(beforePrevious, previous, point, effectiveConfig)) {
                    rejectedSpeed++
                } else {
                    accepted += point
                }
            }
            acceptedPoints += accepted.size
            when (accepted.size) {
                0 -> {
                    Unit
                }

                1 -> {
                    corrected += accepted
                }

                else -> {
                    val smoothed = smooth(accepted, effectiveConfig)
                    rejectedInnovation += smoothed.rejectedInnovation
                    corrected += smoothed.points
                }
            }
        }
        return RouteCorrectionResult(
            route = corrected,
            inputPoints = route.size,
            acceptedPoints = acceptedPoints,
            rejectedAccuracy = rejectedAccuracy,
            rejectedSpeed = rejectedSpeed,
            rejectedInnovation = rejectedInnovation,
        )
    }

    /** Convenience wrapper returning only the corrected track. */
    fun correctRoute(
        route: List<RoutePoint>,
        config: RouteCorrectionConfig = RouteCorrectionConfig(),
    ): List<RoutePoint> = correct(route, config).route

    private data class SmoothResult(
        val points: List<RoutePoint>,
        val rejectedInnovation: Int,
    )

    @Suppress("LongMethod")
    private fun smooth(
        accepted: List<RoutePoint>,
        config: RouteCorrectionConfig,
    ): SmoothResult {
        val origin = accepted.first()
        val metersPerDegreeLon = METERS_PER_DEGREE_LON * cos(Math.toRadians(origin.latitude))
        val fixes =
            accepted.map { point ->
                Fix(
                    point = point,
                    x = (point.longitude - origin.longitude) * metersPerDegreeLon,
                    y = (point.latitude - origin.latitude) * METERS_PER_DEGREE_LAT,
                )
            }
        val history = SmootherHistory()
        var state =
            doubleArrayOf(
                fixes.first().x,
                fixes.first().y,
                0.0,
                0.0,
            )
        var covariance =
            arrayOf(
                doubleArrayOf(INITIAL_POSITION_VARIANCE, 0.0, 0.0, 0.0),
                doubleArrayOf(0.0, INITIAL_POSITION_VARIANCE, 0.0, 0.0),
                doubleArrayOf(0.0, 0.0, INITIAL_VELOCITY_VARIANCE, 0.0),
                doubleArrayOf(0.0, 0.0, 0.0, INITIAL_VELOCITY_VARIANCE),
            )
        var rejectedInnovation = 0
        val acceptedByInnovation = BooleanArray(fixes.size)
        var previousMs = fixes.first().point.elapsedMs
        fixes.forEachIndexed { index, fix ->
            val dtSeconds = ((fix.point.elapsedMs - previousMs).coerceAtLeast(0L)) / MILLIS_PER_SECOND
            val transition = transitionMatrix(dtSeconds)
            if (index > 0) {
                state = multiplyVector(transition, state)
                covariance =
                    add(
                        multiply(multiply(transition, covariance), transpose(transition)),
                        processNoise(dtSeconds, config.accelerationSigmaMps2),
                    )
            }
            history.predicted += state.copyOf()
            history.predictedCov += copyMatrix(covariance)
            history.transitions += transition
            val updated = update(state, covariance, fix, config)
            if (updated == null) {
                rejectedInnovation++
                acceptedByInnovation[index] = false
                history.filtered += state.copyOf()
                history.filteredCov += copyMatrix(covariance)
            } else {
                acceptedByInnovation[index] = true
                state = updated.first
                covariance = updated.second
                history.filtered += state.copyOf()
                history.filteredCov += copyMatrix(covariance)
            }
            previousMs = fix.point.elapsedMs
        }
        val smoothedStates = smoothBackward(history)
        val points =
            fixes.mapIndexedNotNull { index, fix ->
                if (!acceptedByInnovation[index]) {
                    null
                } else {
                    val smoothed = smoothedStates[index]
                    RoutePoint(
                        latitude = origin.latitude + smoothed[1] / METERS_PER_DEGREE_LAT,
                        longitude = origin.longitude + smoothed[0] / metersPerDegreeLon,
                        elapsedMs = fix.point.elapsedMs,
                        accuracyMeters = fix.point.accuracyMeters,
                    )
                }
            }
        return SmoothResult(points, rejectedInnovation)
    }

    /**
     * Kalman measurement update with a Mahalanobis gate. Returns null when the measurement is
     * inconsistent with the predicted state and the gate rejects it.
     */
    private fun update(
        state: DoubleArray,
        covariance: Array<DoubleArray>,
        fix: Fix,
        config: RouteCorrectionConfig,
    ): Pair<DoubleArray, Array<DoubleArray>>? {
        val sigma = max(fix.point.accuracyMeters.toDouble(), config.minAccuracySigmaMeters)
        val variance = sigma * sigma
        val s00 = covariance[0][0] + variance
        val s01 = covariance[0][1]
        val s10 = covariance[1][0]
        val s11 = covariance[1][1] + variance
        val det = s00 * s11 - s01 * s10
        if (abs(det) < ZERO_THRESHOLD) return null
        val inv00 = s11 / det
        val inv01 = -s01 / det
        val inv10 = -s10 / det
        val inv11 = s00 / det
        val innovationX = fix.x - state[0]
        val innovationY = fix.y - state[1]
        val distanceSquared =
            innovationX * (inv00 * innovationX + inv01 * innovationY) +
                innovationY * (inv10 * innovationX + inv11 * innovationY)
        if (distanceSquared.isFinite() && distanceSquared > config.innovationGate && state.any { it != 0.0 }) {
            val moving = state[2] != 0.0 || state[3] != 0.0 || covariance[0][0] > INITIAL_POSITION_VARIANCE
            if (moving) return null
        }
        val phT =
            arrayOf(
                doubleArrayOf(covariance[0][0], covariance[0][1]),
                doubleArrayOf(covariance[1][0], covariance[1][1]),
                doubleArrayOf(covariance[2][0], covariance[2][1]),
                doubleArrayOf(covariance[3][0], covariance[3][1]),
            )
        val inverted = arrayOf(doubleArrayOf(inv00, inv01), doubleArrayOf(inv10, inv11))
        val gain = multiply(phT, inverted)
        val dx = gain[0][0] * innovationX + gain[0][1] * innovationY
        val dy = gain[1][0] * innovationX + gain[1][1] * innovationY
        val dvx = gain[2][0] * innovationX + gain[2][1] * innovationY
        val dvy = gain[3][0] * innovationX + gain[3][1] * innovationY
        val updatedState =
            doubleArrayOf(
                state[0] + dx,
                state[1] + dy,
                state[2] + dvx,
                state[3] + dvy,
            )
        val kh =
            Array(MATRIX_SIZE) { row ->
                DoubleArray(MATRIX_SIZE) { column ->
                    when (column) {
                        0 -> gain[row][0]
                        1 -> gain[row][1]
                        else -> 0.0
                    }
                }
            }
        val identity = identityMatrix()
        val updatedCovariance = multiply(subtract(identity, kh), covariance)
        return updatedState to updatedCovariance
    }

    /** Rauch-Tung-Striebel backward pass over the stored forward-filter arrays. */
    private fun smoothBackward(history: SmootherHistory): List<DoubleArray> {
        val count = history.filtered.size
        val result = history.filtered.map { it.copyOf() }.toMutableList()
        for (index in count - 2 downTo 0) {
            val nextPredictedCov = history.predictedCov[index + 1]
            val inverse = invert4(nextPredictedCov) ?: continue
            val transition = history.transitions[index + 1]
            val coefficient =
                multiply(
                    multiply(history.filteredCov[index], transpose(transition)),
                    inverse,
                )
            val difference =
                DoubleArray(MATRIX_SIZE) { dimension ->
                    result[index + 1][dimension] - history.predicted[index + 1][dimension]
                }
            val correction = multiplyVector(coefficient, difference)
            result[index] =
                DoubleArray(MATRIX_SIZE) { dimension ->
                    history.filtered[index][dimension] + correction[dimension]
                }
        }
        return result
    }

    private fun transitionMatrix(dtSeconds: Double): Array<DoubleArray> =
        arrayOf(
            doubleArrayOf(1.0, 0.0, dtSeconds, 0.0),
            doubleArrayOf(0.0, 1.0, 0.0, dtSeconds),
            doubleArrayOf(0.0, 0.0, 1.0, 0.0),
            doubleArrayOf(0.0, 0.0, 0.0, 1.0),
        )

    private fun processNoise(
        dtSeconds: Double,
        accelerationSigma: Double,
    ): Array<DoubleArray> {
        val q = accelerationSigma * accelerationSigma
        val dt2 = dtSeconds * dtSeconds
        val dt3 = dt2 * dtSeconds
        val dt4 = dt2 * dt2
        val position = q * dt4 / 4.0
        val cross = q * dt3 / 2.0
        val velocity = q * dt2
        return arrayOf(
            doubleArrayOf(position, 0.0, cross, 0.0),
            doubleArrayOf(0.0, position, 0.0, cross),
            doubleArrayOf(cross, 0.0, velocity, 0.0),
            doubleArrayOf(0.0, cross, 0.0, velocity),
        )
    }

    private fun identityMatrix(): Array<DoubleArray> =
        Array(MATRIX_SIZE) { row -> DoubleArray(MATRIX_SIZE) { column -> if (row == column) 1.0 else 0.0 } }

    private fun copyMatrix(matrix: Array<DoubleArray>): Array<DoubleArray> =
        Array(matrix.size) { row -> matrix[row].copyOf() }

    private fun transpose(matrix: Array<DoubleArray>): Array<DoubleArray> =
        Array(matrix[0].size) { row -> DoubleArray(matrix.size) { column -> matrix[column][row] } }

    private fun add(
        first: Array<DoubleArray>,
        second: Array<DoubleArray>,
    ): Array<DoubleArray> =
        Array(first.size) { row ->
            DoubleArray(first[0].size) { column -> first[row][column] + second[row][column] }
        }

    private fun subtract(
        first: Array<DoubleArray>,
        second: Array<DoubleArray>,
    ): Array<DoubleArray> =
        Array(first.size) { row ->
            DoubleArray(first[0].size) { column -> first[row][column] - second[row][column] }
        }

    private fun multiply(
        first: Array<DoubleArray>,
        second: Array<DoubleArray>,
    ): Array<DoubleArray> =
        Array(first.size) { row ->
            DoubleArray(second[0].size) { column ->
                var sum = 0.0
                for (k in second.indices) sum += first[row][k] * second[k][column]
                sum
            }
        }

    private fun multiplyVector(
        matrix: Array<DoubleArray>,
        vector: DoubleArray,
    ): DoubleArray =
        DoubleArray(matrix.size) { row ->
            var sum = 0.0
            for (column in vector.indices) sum += matrix[row][column] * vector[column]
            sum
        }

    /** 4x4 matrix inversion; returns null when the matrix is singular. */
    @Suppress("CyclomaticComplexMethod", "LoopWithTooManyJumpStatements")
    private fun invert4(matrix: Array<DoubleArray>): Array<DoubleArray>? {
        val size = MATRIX_SIZE
        val augmented =
            Array(size) { row ->
                DoubleArray(size * 2) { column ->
                    when {
                        column < size -> matrix[row][column]
                        column - size == row -> 1.0
                        else -> 0.0
                    }
                }
            }
        for (column in 0 until size) {
            var pivot = column
            for (row in column until size) {
                if (abs(augmented[row][column]) > abs(augmented[pivot][column])) pivot = row
            }
            if (abs(augmented[pivot][column]) < ZERO_THRESHOLD) return null
            if (pivot != column) {
                val swap = augmented[column]
                augmented[column] = augmented[pivot]
                augmented[pivot] = swap
            }
            val divisor = augmented[column][column]
            for (index in 0 until size * 2) augmented[column][index] /= divisor
            for (row in 0 until size) {
                if (row == column) continue
                val factor = augmented[row][column]
                if (abs(factor) < ZERO_THRESHOLD) continue
                for (index in 0 until size * 2) {
                    augmented[row][index] -= factor * augmented[column][index]
                }
            }
        }
        return Array(size) { row -> DoubleArray(size) { column -> augmented[row][size + column] } }
    }

    /** Speed of a polyline in km/h; missing-GPS gap chords are ignored. */
    fun maxSpeedKmh(
        route: List<RoutePoint>,
        config: RouteCorrectionConfig = RouteCorrectionConfig(),
    ): Double {
        if (route.size < 2) return 0.0
        var maxSpeed = 0.0
        RouteGeometry.splitSegments(route).forEach { segment ->
            for (index in 1 until segment.size) {
                val previous = segment[index - 1]
                val current = segment[index]
                val dtSeconds = (current.elapsedMs - previous.elapsedMs) / MILLIS_PER_SECOND
                if (dtSeconds <= 0.0) continue
                val distance =
                    MapProjection.distanceMeters(
                        previous.latitude,
                        previous.longitude,
                        current.latitude,
                        current.longitude,
                    )
                val window = max(dtSeconds, config.minSpeedWindowSeconds)
                val speed = distance / window * MPS_TO_KMH
                if (speed > maxSpeed) maxSpeed = speed
            }
        }
        return maxSpeed
    }

    private const val MILLIS_PER_SECOND = 1000.0
    private const val MPS_TO_KMH = 3.6
}
