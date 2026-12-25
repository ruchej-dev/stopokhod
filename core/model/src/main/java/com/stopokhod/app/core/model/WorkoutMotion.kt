package com.stopokhod.app.core.model

/**
 * One raw accelerometer reading delivered to a workout.
 *
 * [dynamicMps2] is the total acceleration magnitude minus gravity in m/s² (can be negative
 * depending on the sensor axis orientation). [linearMps2] is the gravity-free acceleration
 * magnitude when the platform exposes `TYPE_LINEAR_ACCELERATION`, and [lateralMps2] is the
 * horizontal (axis-projected) component estimated with `TYPE_ROTATION_VECTOR` when available.
 */
data class MotionReading(
    val dynamicMps2: Float,
    val linearMps2: Float? = null,
    val lateralMps2: Float? = null,
)

/** Transport type inferred from steps, cadence, accelerometer motion and GPS speed (R8.2). */
enum class RouteTransport {
    WALK,
    BIKE,
    CAR,
    UNKNOWN,
}

/**
 * Motion aggregates of one recorded workout: only per-sample summaries leave the sensor loop,
 * never the raw 10–50 Hz stream (docs/AGENTS.md §4 rule 3, R8.5).
 */
data class WorkoutMotionSummary(
    val averageMps2: Float = 0f,
    val peakMps2: Float = 0f,
    val peakCount: Int = 0,
    val lateralPeakMps2: Float = 0f,
    val sampleCount: Int = 0,
) {
    companion object {
        fun of(samples: List<WorkoutSample>): WorkoutMotionSummary {
            val measured = samples.filter { it.motionSampleCount > 0 || it.motionMps2 > 0f }
            if (measured.isEmpty()) return WorkoutMotionSummary()
            val totalWeight = measured.sumOf { it.motionSampleCount.coerceAtLeast(1) }
            val weighted =
                measured.sumOf { sample ->
                    sample.motionMps2.toDouble() * sample.motionSampleCount.coerceAtLeast(1)
                } / totalWeight
            return WorkoutMotionSummary(
                averageMps2 = weighted.toFloat(),
                peakMps2 = measured.maxOfOrNull { it.peakMotionMps2.coerceAtLeast(it.motionMps2) } ?: 0f,
                peakCount = measured.sumOf { it.motionPeakCount },
                lateralPeakMps2 = measured.maxOfOrNull { it.lateralPeakMps2 } ?: 0f,
                sampleCount = measured.sumOf { it.motionSampleCount },
            )
        }
    }
}
