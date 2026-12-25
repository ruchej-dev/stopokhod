package com.stopokhod.app.core.model

/**
 * One automatic stop detected inside a workout: the user stayed within [radiusMeters] of
 * ([latitude], [longitude]) for [durationMs] even while walking inside a shop or at home (R8.3).
 *
 * A stop is informational: it never excludes time from the workout and never changes distance.
 */
data class RouteStop(
    val startElapsedMs: Long,
    val endElapsedMs: Long,
    val durationMs: Long,
    val steps: Int,
    val distanceMeters: Float,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Float,
)

/** Tunable thresholds of automatic stop detection (R8.3). */
data class StopDetectionConfig(
    /** Maximum distance from the candidate anchor point that still counts as staying there. */
    val radiusMeters: Double = 50.0,
    /** Minimum dwell duration before a stay becomes a stop. */
    val minDurationMs: Long = 180_000L,
    /**
     * Maximum gap between GPS fixes inside a candidate stop. Missing GPS (jamming) is never
     * bridged into a fake stop.
     */
    val maxFixGapMs: Long = 30_000L,
)

/**
 * Pure stop detector: stays within [StopDetectionConfig.radiusMeters] for at least
 * [StopDetectionConfig.minDurationMs] become [RouteStop] entries.
 *
 * Walking inside the radius does not prevent a stop; missing GPS (a gap or a long interval
 * without fixes) resets the candidate because jamming must not look like staying in place.
 */
object StopDetector {
    @Suppress("LoopWithTooManyJumpStatements")
    fun detect(
        route: List<RoutePoint>,
        samples: List<WorkoutSample>,
        config: StopDetectionConfig = StopDetectionConfig(),
    ): List<RouteStop> {
        if (route.size < 2) return emptyList()
        val sorted = route.sortedBy { it.elapsedMs }
        val stops = mutableListOf<RouteStop>()
        var startIndex = 0
        while (startIndex < sorted.size - 1) {
            val anchor = sorted[startIndex]
            var endIndex = startIndex
            var index = startIndex + 1
            while (index < sorted.size) {
                val previous = sorted[index - 1]
                val current = sorted[index]
                val dt = current.elapsedMs - previous.elapsedMs
                if (dt > config.maxFixGapMs || RouteGeometry.isGap(previous, current)) break
                val distance =
                    MapProjection.distanceMeters(
                        anchor.latitude,
                        anchor.longitude,
                        current.latitude,
                        current.longitude,
                    )
                if (distance > config.radiusMeters) break
                endIndex = index
                index++
            }
            val candidate = sorted.subList(startIndex, endIndex + 1)
            if (candidate.size >= 2) {
                val durationMs = candidate.last().elapsedMs - candidate.first().elapsedMs
                if (durationMs >= config.minDurationMs) {
                    stops += buildStop(candidate, samples, durationMs, config)
                }
            }
            startIndex = index.coerceAtLeast(startIndex + 1)
        }
        return stops
    }

    private fun buildStop(
        points: List<RoutePoint>,
        samples: List<WorkoutSample>,
        durationMs: Long,
        config: StopDetectionConfig,
    ): RouteStop {
        val startMs = points.first().elapsedMs
        val endMs = points.last().elapsedMs
        val centered = RouteGeometry.splitSegments(points).firstOrNull().orEmpty()
        val centerLat = centered.sumOf { it.latitude } / centered.size.coerceAtLeast(1)
        val centerLon = centered.sumOf { it.longitude } / centered.size.coerceAtLeast(1)
        var distanceMeters = 0f
        for (index in 1 until centered.size) {
            distanceMeters += RouteGeometry.stepMeters(centered[index - 1], centered[index]).toFloat()
        }
        val steps = (stepsAt(samples, endMs) - stepsAt(samples, startMs)).coerceAtLeast(0)
        return RouteStop(
            startElapsedMs = startMs,
            endElapsedMs = endMs,
            durationMs = durationMs,
            steps = steps,
            distanceMeters = distanceMeters,
            latitude = centerLat,
            longitude = centerLon,
            radiusMeters = config.radiusMeters.toFloat(),
        )
    }

    private fun stepsAt(
        samples: List<WorkoutSample>,
        elapsedMs: Long,
    ): Int {
        if (samples.isEmpty()) return 0
        val sorted = samples.sortedBy { it.elapsedMs }
        var result = sorted.last().steps
        if (elapsedMs <= sorted.first().elapsedMs) {
            result = sorted.first().steps
        } else if (elapsedMs < sorted.last().elapsedMs) {
            for (index in 1 until sorted.size) {
                val previous = sorted[index - 1]
                val current = sorted[index]
                if (elapsedMs <= current.elapsedMs) {
                    val span = (current.elapsedMs - previous.elapsedMs).coerceAtLeast(1L)
                    val fraction = (elapsedMs - previous.elapsedMs).toDouble() / span
                    result = (previous.steps + (current.steps - previous.steps) * fraction).toInt()
                    break
                }
            }
        }
        return result
    }
}
