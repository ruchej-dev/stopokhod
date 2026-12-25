package com.stopokhod.app.core.model

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pure logic of one workout session: steps, distance, speed, cadence, laps and chart samples.
 *
 * Time comes from a monotonic clock passed in by the caller (`elapsedRealtime` on Android), so the
 * engine is independent of the wall clock and fully unit-tested. The foreground service owns the
 * sensors and only forwards readings here (docs/AGENTS.md §4 rule 3).
 *
 * Speed is derived from the step cadence over a sliding window: `speed = cadence × step length`.
 * Distance depends on the [WorkoutKind]:
 *  - [WorkoutKind.FREE]: `steps × step length` (no GPS in this version);
 *  - [WorkoutKind.LAPS]: `completed laps × lap length` plus the estimated current partial lap, so
 *    a stadium lap is exact by definition and its average speed does not depend on calibration.
 */
@Suppress("TooManyFunctions")
class WorkoutEngine(
    private val config: Config,
    private val startedAtEpochMs: Long,
    nowMs: Long,
) {
    /** Configuration captured when the session starts. */
    data class Config(
        val stepLengthCm: Float,
        val source: StepSourceType,
        val kind: WorkoutKind = WorkoutKind.FREE,
        val lapLengthMeters: Float? = null,
        val autoLap: Boolean = false,
        val goalLaps: Int? = null,
        val useGpsDistance: Boolean = false,
        /** Whether rest/sensor advisories are computed for the active workout (R8.6). */
        val remindersEnabled: Boolean = true,
    ) {
        init {
            if (kind == WorkoutKind.LAPS) {
                require(lapLengthMeters != null && lapLengthMeters > 0f) {
                    "Lap length must be positive in LAPS mode, was $lapLengthMeters"
                }
            }
            require(goalLaps == null || goalLaps > 0) { "Goal laps must be positive, was $goalLaps" }
        }
    }

    /** Everything the UI needs while the session is active. */
    data class Snapshot(
        val elapsedMs: Long,
        val steps: Int,
        val distanceMeters: Float,
        val speedKmh: Float,
        val cadenceSpm: Int,
        val metersPerMinute: Float,
        val maxSpeedKmh: Float,
        val paused: Boolean,
        val laps: List<WorkoutLap>,
        val currentLapIndex: Int,
        val currentLapDurationMs: Long,
        val currentLapDistanceMeters: Float,
        val samples: List<WorkoutSample>,
        val advisory: WorkoutAdvisory? = null,
    )

    private data class StepEvent(
        val activeMs: Long,
        val delta: Int,
    )

    private val metersPerStep = config.stepLengthCm / CENTIMETERS_PER_METER
    private val lapLengthMeters = config.lapLengthMeters ?: 0f
    private val events = ArrayDeque<StepEvent>()
    private val laps = mutableListOf<WorkoutLap>()
    private val samples = mutableListOf(WorkoutSample(0L, 0f, 0f, 0))
    private var lastRaw = StepCounter.NO_RAW
    private var steps = 0
    private var activeElapsedMs = 0L
    private var segmentStartMs = nowMs
    private var paused = false
    private var finished = false
    private var lapStartActiveMs = 0L
    private var lapStartSteps = 0
    private var lapCarryMeters = 0f
    private var gpsDistanceMeters = 0f
    private var gpsSpeedKmh = 0f
    private var lapStartGpsDistance = 0f
    private var maxSpeedKmh = 0f
    private var lastSampleElapsedMs = 0L
    private var motionSquareSum = 0.0
    private var motionSampleCount = 0
    private var motionPeakMax = 0f
    private var motionPeakCount = 0
    private var lateralPeakMax = 0f
    private var abovePeakThreshold = false
    private var lastSession: WorkoutSession? = null

    private val usesGpsDistance: Boolean
        get() = config.kind == WorkoutKind.FREE && config.useGpsDistance

    private val distanceMeters: Float
        get() =
            when {
                config.kind == WorkoutKind.LAPS -> laps.size * lapLengthMeters + currentLapDistanceMeters
                usesGpsDistance -> gpsDistanceMeters
                else -> steps * metersPerStep
            }

    private val currentLapDistanceMeters: Float
        get() =
            when {
                config.kind == WorkoutKind.LAPS -> lapCarryMeters + (steps - lapStartSteps) * metersPerStep
                usesGpsDistance -> (gpsDistanceMeters - lapStartGpsDistance).coerceAtLeast(0f)
                else -> (steps - lapStartSteps) * metersPerStep
            }

    /** Cumulative counter event (`TYPE_STEP_COUNTER`): the first event only sets the baseline. */
    fun onCounter(
        raw: Float,
        nowMs: Long,
        maxDelta: Int,
    ): Snapshot {
        if (finished) return snapshot(nowMs)
        val previous = lastRaw
        lastRaw = raw
        val delta =
            when {
                previous == StepCounter.NO_RAW -> 0
                raw < previous -> 0
                else -> (raw - previous).toInt()
            }
        if (previous == StepCounter.NO_RAW || raw < previous) {
            // Keep a zero-delta marker so the first real batch is divided by the real interval.
            if (!paused && !finished) events.addLast(StepEvent(elapsedAt(nowMs), 0))
        }
        if (delta in 1..maxDelta) appendSteps(delta, nowMs)
        return update(nowMs, recordSample = false)
    }

    /** Step detector or accelerometer event with an already counted delta. */
    fun onSteps(
        delta: Int,
        nowMs: Long,
        maxDelta: Int,
    ): Snapshot {
        if (finished) return snapshot(nowMs)
        val safeDelta = delta.coerceIn(0, maxDelta)
        if (safeDelta > 0) appendSteps(safeDelta, nowMs)
        return update(nowMs, recordSample = false)
    }

    /** Periodic tick from the service: refreshes time-based values and chart samples. */
    fun onTick(nowMs: Long): Snapshot = update(nowMs, recordSample = false)

    /**
     * Feeds one dynamic acceleration sample (magnitude minus gravity, m/s²). The next chart sample
     * stores the RMS over the interval; ignored while paused or finished.
     */
    fun onMotionSample(dynamicAccelerationMps2: Float) {
        onMotionSample(MotionReading(dynamicMps2 = dynamicAccelerationMps2))
    }

    /** Feeds one accelerometer reading with optional linear/lateral estimates (R8.5). */
    fun onMotionSample(reading: MotionReading) {
        if (paused || finished || !reading.dynamicMps2.isFinite()) return
        val dynamic = reading.dynamicMps2
        motionSquareSum += dynamic.toDouble() * dynamic
        motionSampleCount++
        val magnitude = abs(dynamic)
        if (magnitude > motionPeakMax) motionPeakMax = magnitude
        if (magnitude >= MOTION_PEAK_THRESHOLD_MPS2 && !abovePeakThreshold) {
            motionPeakCount++
            abovePeakThreshold = true
        } else if (magnitude <= MOTION_PEAK_RELEASE_MPS2) {
            abovePeakThreshold = false
        }
        val lateral = reading.lateralMps2
        if (lateral != null && lateral.isFinite() && lateral > lateralPeakMax) lateralPeakMax = lateral
    }

    /**
     * One accepted location fix: accumulates GPS distance and the current GPS speed for a FREE
     * workout started with the GPS distance switch. Ignored in every other mode.
     */
    fun onGpsSample(
        distanceDeltaMeters: Float,
        speedKmh: Float,
        nowMs: Long,
    ): Snapshot {
        if (finished || paused || !usesGpsDistance) return snapshot(nowMs)
        if (distanceDeltaMeters > 0f) gpsDistanceMeters += distanceDeltaMeters
        gpsSpeedKmh = speedKmh.coerceAtLeast(0f)
        return update(nowMs, recordSample = false)
    }

    fun pause(nowMs: Long): Snapshot {
        if (finished || paused) return snapshot(nowMs)
        val current = update(nowMs, recordSample = true)
        activeElapsedMs = current.elapsedMs
        paused = true
        events.clear()
        gpsSpeedKmh = 0f
        return snapshot(nowMs)
    }

    fun resume(nowMs: Long): Snapshot {
        if (finished || !paused) return snapshot(nowMs)
        paused = false
        segmentStartMs = nowMs
        lastSampleElapsedMs = activeElapsedMs
        return snapshot(nowMs)
    }

    /**
     * Manual lap: closes the current lap on every tap, even when no steps arrived since the
     * previous lap (for example in a vehicle or when the user corrects a lap boundary manually).
     */
    fun addLap(nowMs: Long): Snapshot {
        if (finished || paused) return snapshot(nowMs)
        closeLap(nowMs, manual = true)
        return update(nowMs, recordSample = true)
    }

    fun snapshot(nowMs: Long): Snapshot {
        val elapsed = elapsedAt(nowMs)
        val cadence = cadenceSpm(elapsed)
        val gpsSpeed = usesGpsDistance && !paused
        val metersPerMinute =
            if (gpsSpeed) {
                gpsSpeedKmh * METERS_PER_KM / MINUTES_PER_HOUR
            } else {
                cadence * metersPerStep
            }
        val speedKmh =
            if (paused) {
                0f
            } else if (gpsSpeed) {
                gpsSpeedKmh
            } else {
                metersPerMinute * MINUTES_PER_HOUR / METERS_PER_KM
            }
        return Snapshot(
            elapsedMs = elapsed,
            steps = steps,
            distanceMeters = distanceMeters,
            speedKmh = speedKmh,
            cadenceSpm = cadence,
            metersPerMinute = metersPerMinute,
            maxSpeedKmh = maxSpeedKmh,
            paused = paused,
            laps = laps.toList(),
            currentLapIndex = laps.size + 1,
            currentLapDurationMs = (elapsed - lapStartActiveMs).coerceAtLeast(0L),
            currentLapDistanceMeters = currentLapDistanceMeters,
            samples = samples.toList(),
            advisory =
                if (paused || finished || !config.remindersEnabled) {
                    null
                } else {
                    WorkoutAdvisor.advise(
                        samples = samples,
                        elapsedMs = elapsed,
                        steps = steps,
                    )
                },
        )
    }

    /** Finishes the session: closes the last lap, adds the final chart point and returns the result. */
    fun finish(
        nowMs: Long,
        endedAtEpochMs: Long,
    ): WorkoutSession {
        lastSession?.let { return it }
        val current = update(nowMs, recordSample = true)
        if (config.kind == WorkoutKind.FREE && steps > lapStartSteps) closeLap(nowMs, manual = true)
        val finalSnapshot = snapshot(nowMs)
        activeElapsedMs = finalSnapshot.elapsedMs
        finished = true
        val last = samples.last()
        if (last.elapsedMs != finalSnapshot.elapsedMs || last.steps != finalSnapshot.steps) {
            recordSample(finalSnapshot)
        }
        val elapsed = finalSnapshot.elapsedMs
        val session =
            WorkoutSession(
                startedAtEpochMs = startedAtEpochMs,
                endedAtEpochMs = endedAtEpochMs,
                activeDurationMs = elapsed,
                steps = steps,
                distanceMeters = distanceMeters,
                averageSpeedKmh = speedKmh(distanceMeters, elapsed),
                maxSpeedKmh = maxOf(maxSpeedKmh, current.maxSpeedKmh),
                stepLengthCm = config.stepLengthCm,
                source = config.source,
                kind = config.kind,
                lapLengthMeters = config.lapLengthMeters,
                goalLaps = config.goalLaps,
                usesGpsDistance = usesGpsDistance,
                laps = laps.toList(),
                samples = samples.toList(),
            )
        lastSession = session
        return session
    }

    private fun update(
        nowMs: Long,
        recordSample: Boolean,
    ): Snapshot {
        val current = snapshot(nowMs)
        if (!paused && !finished && current.speedKmh > maxSpeedKmh) {
            maxSpeedKmh = current.speedKmh
        }
        val due = current.elapsedMs - lastSampleElapsedMs >= SAMPLE_INTERVAL_MS
        if (recordSample || due) recordSample(current)
        return current.copy(maxSpeedKmh = maxSpeedKmh, laps = laps.toList(), samples = samples.toList())
    }

    private fun appendSteps(
        delta: Int,
        nowMs: Long,
    ) {
        if (paused || finished) return
        val elapsed = elapsedAt(nowMs)
        steps += delta
        events.addLast(StepEvent(elapsed, delta))
        if (config.kind != WorkoutKind.LAPS || !config.autoLap) return
        // Auto lap estimates the boundary from steps: it may fire a few metres early or late.
        while (currentLapDistanceMeters >= lapLengthMeters && steps > lapStartSteps) {
            closeLap(nowMs, manual = false)
        }
    }

    private fun cadenceSpm(elapsedMs: Long): Int {
        if (paused || finished) return 0
        while (events.isNotEmpty() && elapsedMs - events.first().activeMs > CADENCE_WINDOW_MS) {
            events.removeFirst()
        }
        if (events.isEmpty()) return 0
        val totalSteps = events.sumOf { it.delta }
        if (totalSteps <= 0) return 0
        val span = (elapsedMs - events.first().activeMs).coerceIn(MIN_CADENCE_SPAN_MS, CADENCE_WINDOW_MS)
        val cadence = (totalSteps * MILLIS_PER_MINUTE / span).toInt()
        return cadence.coerceAtMost(MAX_CADENCE_SPM)
    }

    private fun closeLap(
        nowMs: Long,
        manual: Boolean,
    ) {
        val elapsed = elapsedAt(nowMs)
        val lapSteps = steps - lapStartSteps
        val lapDuration = (elapsed - lapStartActiveMs).coerceAtLeast(0L)
        val estimated = currentLapDistanceMeters
        val lapDistance =
            when {
                config.kind == WorkoutKind.LAPS -> lapLengthMeters
                usesGpsDistance -> currentLapDistanceMeters
                else -> lapSteps * metersPerStep
            }
        // An automatic lap snaps to the exact lap length; the overshoot carries into the next lap
        // so the total distance stays continuous. A manual lap starts the next lap from zero.
        val carry =
            if (config.kind == WorkoutKind.LAPS && !manual) {
                (estimated - lapLengthMeters).coerceAtLeast(0f)
            } else {
                0f
            }
        laps.add(
            WorkoutLap(
                index = laps.size + 1,
                durationMs = lapDuration,
                steps = lapSteps,
                distanceMeters = lapDistance,
                averageSpeedKmh = speedKmh(lapDistance, lapDuration),
            ),
        )
        lapStartActiveMs = elapsed
        lapStartSteps = steps
        lapCarryMeters = carry
        lapStartGpsDistance = gpsDistanceMeters
    }

    private fun recordSample(current: Snapshot) {
        val motionMps2 =
            if (motionSampleCount > 0) {
                sqrt(motionSquareSum / motionSampleCount).toFloat()
            } else {
                0f
            }
        samples.add(
            WorkoutSample(
                elapsedMs = current.elapsedMs,
                distanceMeters = current.distanceMeters,
                speedKmh = current.speedKmh,
                steps = current.steps,
                motionMps2 = motionMps2,
                peakMotionMps2 = motionPeakMax,
                motionPeakCount = motionPeakCount,
                lateralPeakMps2 = lateralPeakMax,
                motionSampleCount = motionSampleCount,
            ),
        )
        motionSquareSum = 0.0
        motionSampleCount = 0
        motionPeakMax = 0f
        motionPeakCount = 0
        lateralPeakMax = 0f
        abovePeakThreshold = false
        lastSampleElapsedMs = current.elapsedMs
    }

    private fun elapsedAt(nowMs: Long): Long =
        if (paused || finished) {
            activeElapsedMs
        } else {
            activeElapsedMs + (nowMs - segmentStartMs).coerceAtLeast(0L)
        }

    private companion object {
        const val CENTIMETERS_PER_METER = 100f
        const val METERS_PER_KM = 1000f
        const val MINUTES_PER_HOUR = 60f
        const val MILLIS_PER_MINUTE = 60_000f
        const val CADENCE_WINDOW_MS = 8_000L
        const val MIN_CADENCE_SPAN_MS = 500L
        const val MAX_CADENCE_SPM = 260
        const val SAMPLE_INTERVAL_MS = 5_000L
        const val MOTION_PEAK_THRESHOLD_MPS2 = 1.5f
        const val MOTION_PEAK_RELEASE_MPS2 = 0.8f
    }
}

private fun speedKmh(
    distanceMeters: Float,
    durationMs: Long,
): Float = if (durationMs <= 0L) 0f else distanceMeters / (durationMs / 1000f) * 3.6f
