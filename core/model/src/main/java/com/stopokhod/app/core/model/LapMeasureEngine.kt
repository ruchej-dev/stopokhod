package com.stopokhod.app.core.model

/**
 * Pure state and math of one GPS lap measurement.
 *
 * The engine accumulates a route from accepted location fixes, excludes paused movement from
 * both distance and active elapsed time, and splits the track into segments at each pause so
 * movement during a pause is never measured as part of the circle. The foreground service only
 * forwards platform fixes here (docs/AGENTS.md §4 rule 3).
 */
class LapMeasureEngine(
    nowMs: Long,
    private val correctionEnabled: Boolean = true,
    private val config: RouteCorrectionConfig = RouteCorrectionConfig(),
    private val minPointDistanceMeters: Float = DEFAULT_MIN_POINT_DISTANCE_METERS,
) {
    /** Everything the UI needs while the measurement runs. */
    data class Snapshot(
        val elapsedMs: Long,
        val distanceMeters: Float,
        val speedKmh: Float,
        val paused: Boolean,
        val pointCount: Int,
    )

    /** Final measured circle: corrected length, active duration and the recorded track. */
    data class Result(
        val distanceMeters: Float,
        val durationMs: Long,
        val route: List<RoutePoint>,
    )

    private val segments = mutableListOf<MutableList<RoutePoint>>()
    private var currentSegment: MutableList<RoutePoint>? = null
    private var activeElapsedMs = 0L
    private var segmentStartMs = nowMs
    private var paused = false
    private var finished = false
    private var liveDistanceMeters = 0f
    private var speedKmh = 0f
    private var totalPoints = 0
    private var beforeLastAccepted: RoutePoint? = null
    private var lastAccepted: RoutePoint? = null
    private var lastFixAtMs = nowMs
    private var lastResult: Result? = null

    /**
     * Adds one platform fix. Returns true when the fix was accepted into the route.
     *
     * Fixes during a pause, with poor reported accuracy or implying an impossible jump are
     * ignored; the caller can update the UI with [snapshot] either way.
     */
    fun addLocation(
        latitude: Double,
        longitude: Double,
        accuracyMeters: Float,
        nowMs: Long,
    ): Boolean {
        if (paused || finished) return false
        if (!latitude.isFinite() || !longitude.isFinite()) return false
        val candidate = RoutePoint(latitude, longitude, elapsedAt(nowMs), accuracyMeters)
        if (!isAccepted(candidate, accuracyMeters)) return false
        return appendAccepted(candidate, nowMs)
    }

    private fun isAccepted(
        candidate: RoutePoint,
        accuracyMeters: Float,
    ): Boolean =
        if (correctionEnabled) {
            RouteCorrection.isPlausible(beforeLastAccepted, lastAccepted, candidate, config)
        } else {
            accuracyMeters <= FALLBACK_MAX_ACCURACY_METERS
        }

    private fun appendAccepted(
        candidate: RoutePoint,
        nowMs: Long,
    ): Boolean {
        val previous = lastAccepted
        val distance =
            if (previous == null) {
                0f
            } else {
                MapProjection
                    .distanceMeters(
                        previous.latitude,
                        previous.longitude,
                        candidate.latitude,
                        candidate.longitude,
                    ).toFloat()
            }
        if (previous != null && distance < minPointDistanceMeters) return false
        val segment =
            currentSegment ?: mutableListOf<RoutePoint>().also {
                currentSegment = it
                segments += it
            }
        if (previous != null) {
            liveDistanceMeters += distance
            speedKmh =
                if (candidate.elapsedMs > previous.elapsedMs) {
                    distance / ((candidate.elapsedMs - previous.elapsedMs) / MILLIS_PER_SECOND) * MPS_TO_KMH
                } else {
                    0f
                }
        } else {
            speedKmh = 0f
        }
        segment += candidate
        beforeLastAccepted = previous
        lastAccepted = candidate
        totalPoints++
        lastFixAtMs = nowMs
        return true
    }

    /** Freezes active time and closes the current segment; later fixes start a new segment. */
    fun pause(nowMs: Long) {
        if (paused || finished) return
        activeElapsedMs = elapsedAt(nowMs)
        paused = true
        speedKmh = 0f
        beforeLastAccepted = null
        lastAccepted = null
        currentSegment = null
    }

    fun resume(nowMs: Long) {
        if (!paused || finished) return
        paused = false
        segmentStartMs = nowMs
        lastFixAtMs = nowMs
    }

    /** Refreshes time-based values and drops stale speed when no GPS fixes arrive. */
    fun tick(nowMs: Long): Snapshot {
        if (!paused && !finished && nowMs - lastFixAtMs > STALE_FIX_MS) speedKmh = 0f
        return snapshot(nowMs)
    }

    fun snapshot(nowMs: Long): Snapshot =
        Snapshot(
            elapsedMs = elapsedAt(nowMs),
            distanceMeters = liveDistanceMeters,
            speedKmh = if (paused) 0f else speedKmh,
            paused = paused,
            pointCount = totalPoints,
        )

    /**
     * Finishes the measurement: corrects every segment separately (so a pause gap is not seen
     * as a jump), concatenates the track and sums segment lengths.
     */
    fun finish(nowMs: Long): Result {
        lastResult?.let { return it }
        activeElapsedMs = elapsedAt(nowMs)
        finished = true
        paused = false
        speedKmh = 0f
        val correctedSegments =
            segments.map { segment ->
                val points = segment.toList()
                if (correctionEnabled && points.size > 1) {
                    RouteCorrection.correctRoute(points, config)
                } else {
                    points
                }
            }
        val route = correctedSegments.flatten()
        val distanceMeters =
            correctedSegments.sumOf { segment -> MapProjection.routeLengthMeters(segment).toDouble() }.toFloat()
        val result = Result(distanceMeters, activeElapsedMs, route)
        lastResult = result
        return result
    }

    private fun elapsedAt(nowMs: Long): Long =
        if (paused || finished) {
            activeElapsedMs
        } else {
            activeElapsedMs + (nowMs - segmentStartMs).coerceAtLeast(0L)
        }

    private companion object {
        const val DEFAULT_MIN_POINT_DISTANCE_METERS = 1f
        const val FALLBACK_MAX_ACCURACY_METERS = 80f
        const val STALE_FIX_MS = 5_000L
        const val MILLIS_PER_SECOND = 1000f
        const val MPS_TO_KMH = 3.6f
    }
}
