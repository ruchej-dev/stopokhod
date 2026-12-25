package com.stopokhod.app.core.model

/** Active-workout recommendation generated from sensor agreement (R8.6). */
enum class WorkoutAdvisory {
    /** Accelerometer and steps show a long rest: suggest pausing instead of recording idle time. */
    REST_OFFER_PAUSE,

    /** Motion exists while the step sensor reports no steps: possibly a silent/blocked sensor. */
    STEP_SENSOR_SILENT,
}

/** Tunable thresholds of [WorkoutAdvisor]. */
data class WorkoutAdvisorConfig(
    val restWindowMs: Long = 120_000L,
    val sensorSilenceWindowMs: Long = 120_000L,
    val restMotionMps2: Float = 0.35f,
    val activeMotionMps2: Float = 0.60f,
    /** Recent speed (km/h) that marks a vehicle and suppresses false rest/sensor warnings. */
    val recentVehicleSpeedKmh: Float = 25f,
    /** How long a recent high speed suppresses warnings (covers a traffic light). */
    val vehicleMemoryMs: Long = 300_000L,
)

/**
 * Pure workout advisory state machine (R8.6).
 *
 * A stop (R8.3) is a route event that keeps recording; a pause excludes time. Therefore the
 * advisor only *suggests* pausing after a long rest and warns when motion continues while the
 * step sensor stays silent. Warnings are suppressed in a vehicle (recent speed or vehicle-like
 * accelerometer vibration with no steps) including a traffic light and jammed GPS.
 */
object WorkoutAdvisor {
    fun advise(
        samples: List<WorkoutSample>,
        elapsedMs: Long,
        steps: Int,
        config: WorkoutAdvisorConfig = WorkoutAdvisorConfig(),
    ): WorkoutAdvisory? {
        if (elapsedMs < config.restWindowMs) return null
        if (isVehicle(samples, elapsedMs, steps, config)) return null
        return restAdvisory(samples, elapsedMs, steps, config)
            ?: silentSensorAdvisory(samples, elapsedMs, steps, config)
    }

    private fun isVehicle(
        samples: List<WorkoutSample>,
        elapsedMs: Long,
        steps: Int,
        config: WorkoutAdvisorConfig,
    ): Boolean {
        val recentVehicle =
            samples.any { sample ->
                val age = elapsedMs - sample.elapsedMs
                age in 0L..config.vehicleMemoryMs && sample.speedKmh >= config.recentVehicleSpeedKmh
            }
        if (recentVehicle) return true
        val recentSamples = samples.filter { it.elapsedMs in (elapsedMs - config.vehicleMemoryMs)..elapsedMs }
        if (recentSamples.isEmpty()) return false
        val features =
            TransportFeatures(
                steps = steps - recentSamples.first().steps,
                activeDurationMs = config.sensorSilenceWindowMs,
                averageSpeedKmh = recentSamples.map { it.speedKmh }.average().toFloat(),
                maxSpeedKmh = recentSamples.maxOf { it.speedKmh },
                averageMotionMps2 = averageMotion(recentSamples),
                peakMotionMps2 = recentSamples.maxOf { it.peakMotionMps2 },
                motionSampleCount = recentSamples.sumOf { it.motionSampleCount },
                gpsMoving = false,
            )
        return TransportClassifier.classify(features).transport == RouteTransport.CAR
    }

    private fun restAdvisory(
        samples: List<WorkoutSample>,
        elapsedMs: Long,
        steps: Int,
        config: WorkoutAdvisorConfig,
    ): WorkoutAdvisory? {
        val restSamples = windowSamples(samples, elapsedMs, config.restWindowMs) ?: return null
        val motionSamples = restSamples.filter { it.motionSampleCount > 0 || it.motionMps2 > 0f }
        if (motionSamples.isEmpty()) return null
        val stepsDelta = steps - restSamples.first().steps
        val allRest = motionSamples.all { it.motionMps2 <= config.restMotionMps2 }
        return if (stepsDelta <= 0 && allRest) WorkoutAdvisory.REST_OFFER_PAUSE else null
    }

    private fun silentSensorAdvisory(
        samples: List<WorkoutSample>,
        elapsedMs: Long,
        steps: Int,
        config: WorkoutAdvisorConfig,
    ): WorkoutAdvisory? {
        val silentSamples = windowSamples(samples, elapsedMs, config.sensorSilenceWindowMs) ?: return null
        val motionSamples = silentSamples.filter { it.motionSampleCount > 0 || it.motionMps2 > 0f }
        if (motionSamples.isEmpty()) return null
        val stepsDelta = steps - silentSamples.first().steps
        return if (stepsDelta <= 0 && averageMotion(motionSamples) >= config.activeMotionMps2) {
            WorkoutAdvisory.STEP_SENSOR_SILENT
        } else {
            null
        }
    }

    private fun windowSamples(
        samples: List<WorkoutSample>,
        elapsedMs: Long,
        windowMs: Long,
    ): List<WorkoutSample>? {
        val windowStart = elapsedMs - windowMs
        val relevant = samples.filter { it.elapsedMs in windowStart..elapsedMs }.sortedBy { it.elapsedMs }
        if (relevant.size < 2) return null
        // Require samples to cover almost the whole window, otherwise a fresh session would fire.
        if (relevant.first().elapsedMs > windowStart + SAMPLE_TOLERANCE_MS) return null
        return relevant
    }

    private fun averageMotion(samples: List<WorkoutSample>): Float {
        val totalWeight = samples.sumOf { it.motionSampleCount.coerceAtLeast(1) }
        if (totalWeight == 0) return 0f
        val sum =
            samples.sumOf { sample ->
                sample.motionMps2.toDouble() * sample.motionSampleCount.coerceAtLeast(1)
            }
        return (sum / totalWeight).toFloat()
    }

    private const val SAMPLE_TOLERANCE_MS = 15_000L
}
