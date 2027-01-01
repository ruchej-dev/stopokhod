package com.stopokhod.app.core.model

/** Features used to classify how a workout route was travelled (R8.2). */
data class TransportFeatures(
    val steps: Int,
    val activeDurationMs: Long,
    val averageSpeedKmh: Float,
    val maxSpeedKmh: Float,
    val averageMotionMps2: Float,
    val peakMotionMps2: Float,
    val motionSampleCount: Int,
    val gpsMoving: Boolean,
    /** Longest continuous run at or above [TransportClassifier.CAR_SPEED_KMH], in milliseconds. */
    val sustainedCarMs: Long = 0L,
    /** Distance covered during that fastest sustained run, in metres. */
    val fastDistanceMeters: Float = 0f,
)

/** Classified transport and its confidence in `0..1`. */
data class TransportVerdict(
    val transport: RouteTransport,
    val confidence: Float,
)

/**
 * Pure transport classifier: WALK / BIKE / CAR from steps and cadence, accelerometer motion and
 * GPS speed. It is used as confirmation of the vehicle icon and stored separately from
 * [WorkoutKind] so FREE/LAPS and transport never mix.
 *
 * Accelerometer motion also catches a vehicle when GPS is jammed or route recording is off:
 * sustained motion with no steps and no cadence is classified as CAR instead of WALK.
 */
object TransportClassifier {
    const val CAR_SPEED_KMH = 45f
    const val CAR_AVERAGE_SPEED_KMH = 35f
    const val BIKE_MIN_SPEED_KMH = 12f
    const val BIKE_MAX_SPEED_KMH = 35f
    const val RUNNING_CADENCE_SPM = 140
    const val WALK_CADENCE_SPM = 25
    const val CAR_VIBRATION_MPS2 = 0.9f
    const val CAR_MIN_SUSTAINED_MS = 10_000L
    const val CAR_MIN_FAST_DISTANCE_METERS = 100f

    fun classify(features: TransportFeatures): TransportVerdict {
        val metrics = Metrics.of(features)
        return when {
            isCarBySpeed(metrics, features) -> TransportVerdict(RouteTransport.CAR, 0.95f)
            isCarByVibration(metrics, features) -> TransportVerdict(RouteTransport.CAR, 0.7f)
            isBike(metrics, features) -> TransportVerdict(RouteTransport.BIKE, 0.8f)
            isWalkByCadence(metrics) -> TransportVerdict(RouteTransport.WALK, 0.9f)
            features.steps > 0 -> TransportVerdict(RouteTransport.WALK, 0.6f)
            features.activeDurationMs <= 0L && hasMotorVibration(features) -> TransportVerdict(RouteTransport.CAR, 0.3f)
            else -> TransportVerdict(RouteTransport.UNKNOWN, 0f)
        }
    }

    private data class Metrics(
        val cadence: Int,
        val averageSpeed: Float,
        val maxSpeed: Float,
    ) {
        companion object {
            fun of(features: TransportFeatures): Metrics {
                val cadence =
                    if (features.activeDurationMs <= 0L) {
                        0
                    } else {
                        (features.steps * MILLIS_PER_MINUTE / features.activeDurationMs).toInt()
                    }
                return Metrics(
                    cadence = cadence,
                    averageSpeed = features.averageSpeedKmh.coerceAtLeast(0f),
                    maxSpeed = features.maxSpeedKmh.coerceAtLeast(0f),
                )
            }
        }
    }

    private fun isCarBySpeed(
        metrics: Metrics,
        features: TransportFeatures,
    ): Boolean {
        val lowCadence = metrics.cadence < WALK_CADENCE_SPM
        val sustainedFast =
            metrics.maxSpeed >= CAR_SPEED_KMH &&
                features.sustainedCarMs >= CAR_MIN_SUSTAINED_MS &&
                features.fastDistanceMeters >= CAR_MIN_FAST_DISTANCE_METERS
        val brisk = metrics.averageSpeed >= CAR_AVERAGE_SPEED_KMH && lowCadence
        return sustainedFast || brisk
    }

    private fun isCarByVibration(
        metrics: Metrics,
        features: TransportFeatures,
    ): Boolean {
        val motionAvailable = features.motionSampleCount > 0
        val vibration = features.averageMotionMps2 >= CAR_VIBRATION_MPS2
        val lowCadence = metrics.cadence < WALK_CADENCE_SPM
        val slowAverage = metrics.averageSpeed < BIKE_MIN_SPEED_KMH
        // Slow GPS fixes (traffic, coarse network location) must not hide sustained vehicle
        // vibration, but smooth motion plus low cadence still keeps walking with foot strikes out.
        return motionAvailable &&
            slowAverage &&
            vibration &&
            lowCadence &&
            smoothMotion(features)
    }

    private fun isBike(
        metrics: Metrics,
        features: TransportFeatures,
    ): Boolean {
        val speedInRange = metrics.averageSpeed >= BIKE_MIN_SPEED_KMH && metrics.averageSpeed < BIKE_MAX_SPEED_KMH
        val belowCar = metrics.maxSpeed < CAR_SPEED_KMH
        val notRunning = metrics.cadence < RUNNING_CADENCE_SPM
        return features.gpsMoving && speedInRange && belowCar && notRunning
    }

    private fun isWalkByCadence(metrics: Metrics): Boolean =
        metrics.cadence >= WALK_CADENCE_SPM && metrics.averageSpeed < BIKE_MIN_SPEED_KMH

    private fun hasMotorVibration(features: TransportFeatures): Boolean =
        features.motionSampleCount > 0 && features.averageMotionMps2 >= CAR_VIBRATION_MPS2

    /** Builds classifier features from a finished session using the accuracy-filtered route. */
    fun featuresOf(session: WorkoutSession): TransportFeatures {
        val rawRoute = session.route
        val route =
            if (rawRoute.size > 1) {
                RouteCorrection.correctRoute(rawRoute)
            } else {
                rawRoute
            }
        val routeLength = if (route.size > 1) RouteGeometry.lengthMeters(route) else 0f
        val gpsAverageSpeed =
            if (route.size > 1 && session.activeDurationMs > 0L) {
                routeLength / (session.activeDurationMs / 1000f) * 3.6f
            } else {
                session.averageSpeedKmh
            }
        val gpsMaxSpeed =
            if (route.size > 1) {
                RouteCorrection.maxSpeedKmh(route).toFloat()
            } else {
                session.maxSpeedKmh
            }
        val fastRun = sustainedFastRun(route)
        val motion = WorkoutMotionSummary.of(session.samples)
        val motionSampleCount = session.samples.sumOf { it.motionSampleCount }
        return TransportFeatures(
            steps = session.steps,
            activeDurationMs = session.activeDurationMs,
            averageSpeedKmh = gpsAverageSpeed,
            maxSpeedKmh = maxOf(gpsMaxSpeed, session.maxSpeedKmh),
            averageMotionMps2 = motion.averageMps2,
            peakMotionMps2 = motion.peakMps2,
            motionSampleCount = motionSampleCount,
            gpsMoving = route.size > 1,
            sustainedCarMs = fastRun.durationMs,
            fastDistanceMeters = fastRun.distanceMeters,
        )
    }

    private data class FastRun(
        val durationMs: Long,
        val distanceMeters: Float,
    )

    private fun sustainedFastRun(route: List<RoutePoint>): FastRun {
        var best = FastRun(0L, 0f)
        RouteGeometry.splitSegments(route).forEach { segment ->
            var runMs = 0L
            var runDistance = 0f
            for (index in 1 until segment.size) {
                val previous = segment[index - 1]
                val current = segment[index]
                val dtMs = current.elapsedMs - previous.elapsedMs
                if (dtMs <= 0L) {
                    runMs = 0L
                    runDistance = 0f
                    continue
                }
                val distance =
                    MapProjection
                        .distanceMeters(
                            previous.latitude,
                            previous.longitude,
                            current.latitude,
                            current.longitude,
                        ).toFloat()
                val speedKmh =
                    distance / (maxOf(dtMs, MIN_SPEED_WINDOW_MS) / MILLIS_PER_SECOND) * MPS_TO_KMH
                if (speedKmh >= CAR_SPEED_KMH) {
                    runMs += dtMs
                    runDistance += distance
                    if (runMs > best.durationMs ||
                        (runMs == best.durationMs && runDistance > best.distanceMeters)
                    ) {
                        best = FastRun(runMs, runDistance)
                    }
                } else {
                    runMs = 0L
                    runDistance = 0f
                }
            }
        }
        return best
    }

    /** Vehicle vibration is smooth (peak close to RMS); walking has sharp foot-strike peaks. */
    private fun smoothMotion(features: TransportFeatures): Boolean {
        val noPeakRecorded = features.peakMotionMps2 <= 0f
        val smooth = features.peakMotionMps2 <= features.averageMotionMps2 * MAX_SMOOTH_PEAK_RATIO
        return noPeakRecorded || smooth
    }

    private const val MILLIS_PER_MINUTE = 60_000L
    private const val MILLIS_PER_SECOND = 1_000f
    private const val MIN_SPEED_WINDOW_MS = 1_000L
    private const val MPS_TO_KMH = 3.6f
    private const val MAX_SMOOTH_PEAK_RATIO = 1.6f
}
