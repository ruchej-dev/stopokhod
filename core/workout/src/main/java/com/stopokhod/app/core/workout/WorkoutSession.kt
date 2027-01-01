package com.stopokhod.app.core.workout

import android.os.Handler
import android.os.SystemClock
import android.util.Log
import com.stopokhod.app.core.data.WorkoutRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.CalibrationRunState
import com.stopokhod.app.core.model.LapMeasureEngine
import com.stopokhod.app.core.model.LapMeasureState
import com.stopokhod.app.core.model.MapProjection
import com.stopokhod.app.core.model.RouteCorrection
import com.stopokhod.app.core.model.RouteCorrectionConfig
import com.stopokhod.app.core.model.RouteGeometry
import com.stopokhod.app.core.model.RouteMotionValidation
import com.stopokhod.app.core.model.RoutePoint
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepAccumulator
import com.stopokhod.app.core.model.StopDetector
import com.stopokhod.app.core.model.TrackingFailure
import com.stopokhod.app.core.model.TransportClassifier
import com.stopokhod.app.core.model.WorkoutEngine
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutPlan
import com.stopokhod.app.core.model.WorkoutState
import com.stopokhod.app.core.sensor.StepOutput
import com.stopokhod.app.core.sensor.StepSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * One live workout or calibration run inside [WorkoutService].
 *
 * All callbacks and ticks arrive on the sensor [Handler] thread. Sensor listeners are unregistered
 * as soon as the session pauses or ends, so no expensive sensor keeps running after a workout
 * (the requirement behind this feature).
 */
@Suppress("TooManyFunctions")
internal class WorkoutSession(
    private val settings: SettingsRepository,
    private val workouts: WorkoutRepository,
    private val store: WorkoutStateStore,
    private val createSource: (Sensitivity, Handler, StepOutput) -> StepSource?,
    private val handler: Handler,
    private val notification: WorkoutNotification,
    private val persistScope: CoroutineScope,
    private val locationSource: LocationSource,
    private val accelerometerMonitor: AccelerometerMonitor,
    private val hasLocationPermission: () -> Boolean,
    private val nowMs: () -> Long = SystemClock::elapsedRealtime,
    private val wallNowMs: () -> Long = System::currentTimeMillis,
) {
    private enum class Mode { NONE, WORKOUT, CALIBRATION, MEASURE }

    private val output =
        object : StepOutput {
            override fun onRawCounter(raw: Float) = handleRaw(raw)

            override fun onSteps(delta: Int) = handleDelta(delta)
        }

    private val tick =
        object : Runnable {
            override fun run() {
                if (mode == Mode.NONE) return
                handler.postDelayed(this, TICK_INTERVAL_MS)
                onTick()
            }
        }

    private var mode = Mode.NONE
    private var source: StepSource? = null
    private var engine: WorkoutEngine? = null
    private var config: WorkoutEngine.Config? = null
    private var measureEngine: LapMeasureEngine? = null
    private var accumulator = StepAccumulator()
    private var calibrationSteps = 0
    private var calibrationStartMs = 0L
    private var lastNotifyMs = 0L
    private val routeSegments = mutableListOf<MutableList<RoutePoint>>()
    private var routeSegment: MutableList<RoutePoint>? = null
    private val rawRouteSegments = mutableListOf<MutableList<RoutePoint>>()
    private var rawRouteSegment: MutableList<RoutePoint>? = null
    private var cachedRoute: List<RoutePoint> = emptyList()
    private var cachedRouteCount = 0
    private var lastLocation: RoutePoint? = null
    private var beforeLastLocation: RoutePoint? = null
    private var lastLocationAtMs = 0L
    private var routeRequested = false
    private var routeRecording = false
    private var useGpsDistance = false
    private var routeCorrectionEnabled = true
    private var recordAccelerometer = false

    val isActive: Boolean get() = mode != Mode.NONE

    val isWorkout: Boolean get() = mode == Mode.WORKOUT

    val isMeasure: Boolean get() = mode == Mode.MEASURE

    fun startWorkout(plan: WorkoutPlan): Boolean {
        if (mode != Mode.NONE) return false
        val created = createSource(settings.sensitivity.value, handler, output)
        if (created == null || !created.start()) {
            Log.w(TAG, "No usable step source for the workout")
            store.setWorkout(WorkoutState.Failed(TrackingFailure.NO_SENSOR))
            return false
        }
        lastNotifyMs = 0L
        routeSegments.clear()
        routeSegment = null
        rawRouteSegments.clear()
        rawRouteSegment = null
        cachedRoute = emptyList()
        cachedRouteCount = 0
        lastLocation = null
        beforeLastLocation = null
        routeCorrectionEnabled = settings.settings.value.routeCorrectionEnabled
        recordAccelerometer = settings.settings.value.recordAccelerometer
        routeRequested = plan.recordRoute && hasLocationPermission()
        if (routeRequested) startLocationUpdates()
        // Without a live location source GPS distance would stay at zero for the whole session;
        // fall back to step-based distance when the route cannot be recorded.
        useGpsDistance = plan.kind == WorkoutKind.FREE && routeRecording && plan.useGpsDistance
        val engineConfig =
            WorkoutEngine.Config(
                stepLengthCm = settings.stepLength.value.centimeters,
                source = created.type,
                kind = plan.kind,
                lapLengthMeters = plan.lapLengthMeters,
                autoLap = plan.autoLap,
                goalLaps = plan.goalLaps,
                useGpsDistance = useGpsDistance,
                remindersEnabled = settings.settings.value.workoutRemindersEnabled,
            )
        source = created
        config = engineConfig
        engine = WorkoutEngine(engineConfig, startedAtEpochMs = wallNowMs(), nowMs = nowMs())
        mode = Mode.WORKOUT
        startAccelerometer()
        publishWorkout(forceNotify = true)
        scheduleTick()
        return true
    }

    /** Starts a standalone GPS lap measurement (no step sensor, no workout history entry). */
    fun startLapMeasurement(): Boolean {
        if (mode != Mode.NONE) return false
        if (!hasLocationPermission()) {
            Log.w(TAG, "Location permission is missing for the lap measurement")
            store.setLapMeasure(LapMeasureState.Failed(TrackingFailure.MISSING_PERMISSION))
            return false
        }
        routeCorrectionEnabled = settings.settings.value.routeCorrectionEnabled
        startLocationUpdates()
        if (!routeRecording) {
            store.setLapMeasure(LapMeasureState.Failed(TrackingFailure.START_REJECTED))
            return false
        }
        measureEngine = LapMeasureEngine(nowMs(), correctionEnabled = routeCorrectionEnabled)
        mode = Mode.MEASURE
        lastNotifyMs = 0L
        publishLapMeasure(forceNotify = true)
        scheduleTick()
        return true
    }

    fun startCalibration(): Boolean {
        if (mode != Mode.NONE) return false
        val created = createSource(settings.sensitivity.value, handler, output)
        if (created == null || !created.start()) {
            Log.w(TAG, "No usable step source for the calibration")
            store.setCalibration(CalibrationRunState.Failed(TrackingFailure.NO_SENSOR))
            return false
        }
        source = created
        accumulator = StepAccumulator()
        calibrationSteps = 0
        calibrationStartMs = nowMs()
        mode = Mode.CALIBRATION
        lastNotifyMs = 0L
        publishCalibration(forceNotify = true)
        scheduleTick()
        return true
    }

    fun pause() {
        if (mode != Mode.WORKOUT) return
        val current = engine ?: return
        current.pause(nowMs())
        stopSource()
        stopLocationUpdates()
        // Close the route segment so movement during the pause is neither measured nor treated
        // as a jump by the correction filter when the workout resumes.
        routeSegment = null
        rawRouteSegment = null
        lastLocation = null
        beforeLastLocation = null
        stopAccelerometer()
        publishWorkout(forceNotify = true)
    }

    fun resume() {
        if (mode != Mode.WORKOUT) return
        val current = engine ?: return
        if (!current.snapshot(nowMs()).paused) return
        val created = createSource(settings.sensitivity.value, handler, output)
        if (created == null || !created.start()) {
            Log.w(TAG, "Cannot restart the step source; the workout stays paused")
            return
        }
        source = created
        current.resume(nowMs())
        if (routeRequested) startLocationUpdates()
        startAccelerometer()
        publishWorkout(forceNotify = true)
    }

    fun lap() {
        if (mode != Mode.WORKOUT) return
        engine?.addLap(nowMs()) ?: return
        publishWorkout(forceNotify = true)
    }

    fun pauseLapMeasurement() {
        if (mode != Mode.MEASURE) return
        val current = measureEngine ?: return
        current.pause(nowMs())
        stopLocationUpdates()
        publishLapMeasure(forceNotify = true)
    }

    fun resumeLapMeasurement() {
        if (mode != Mode.MEASURE) return
        val current = measureEngine ?: return
        if (!current.snapshot(nowMs()).paused) return
        startLocationUpdates()
        if (!routeRecording) {
            Log.w(TAG, "Location updates are unavailable; the lap measurement stays paused")
            return
        }
        current.resume(nowMs())
        publishLapMeasure(forceNotify = true)
    }

    fun finishLapMeasurement() {
        if (mode != Mode.MEASURE) return
        val current = measureEngine ?: return
        val result = current.finish(nowMs())
        stopSensors()
        mode = Mode.NONE
        measureEngine = null
        store.setLapMeasure(
            LapMeasureState.Finished(
                distanceMeters = result.distanceMeters,
                durationMs = result.durationMs,
                route = result.route,
            ),
        )
    }

    /** Stops the measurement without publishing a result. */
    fun discardLapMeasurement() {
        if (mode == Mode.MEASURE) {
            stopSensors()
            mode = Mode.NONE
            measureEngine = null
        }
        store.setLapMeasure(LapMeasureState.Idle)
    }

    fun finish() {
        if (mode != Mode.WORKOUT) return
        val current = engine ?: return
        val finished = current.finish(nowMs(), wallNowMs())
        stopSensors()
        // Persist the raw recorded points; correction is applied only for display/analysis so
        // the user can still switch to the original track later.
        val route = rawRouteSegments.flatten()
        val motion = RouteMotionValidation.analyze(route, finished.samples)
        val flaggedRoute = RouteMotionValidation.applyToRoute(route, motion)
        val stops = StopDetector.detect(route, finished.samples)
        val withRoute =
            finished.copy(
                route = flaggedRoute,
                stops = stops,
                motionValidated = motion.validated,
                motionConfirmedDistanceMeters = motion.confirmedDistanceMeters,
                motionUnconfirmedDistanceMeters = motion.unconfirmedDistanceMeters,
                motionGapConfirmedMs = motion.confirmedGapMs,
                motionGapUnconfirmedMs = motion.unconfirmedGapMs,
            )
        val transport = TransportClassifier.classify(TransportClassifier.featuresOf(withRoute))
        val session =
            withRoute.copy(
                routeTransport = transport.transport,
                routeTransportConfidence = transport.confidence,
            )
        val hasRoute = route.size > 1
        mode = Mode.NONE
        engine = null
        config = null
        routeRequested = false
        routeSegments.clear()
        routeSegment = null
        rawRouteSegments.clear()
        rawRouteSegment = null
        cachedRoute = emptyList()
        cachedRouteCount = 0
        lastLocation = null
        beforeLastLocation = null
        store.setWorkout(WorkoutState.Idle)
        if (session.steps <= 0 && !hasRoute) return
        persistScope.launch {
            workouts
                .save(session)
                .onSuccess { id -> store.setFinishedSessionId(id) }
                .onFailure { error -> Log.e(TAG, "Cannot save the workout session", error) }
        }
    }

    fun stopCalibration() {
        if (mode != Mode.CALIBRATION) return
        val elapsed = (nowMs() - calibrationStartMs).coerceAtLeast(0L)
        stopSensors()
        mode = Mode.NONE
        store.setCalibration(CalibrationRunState.Finished(calibrationSteps, elapsed))
    }

    /** Leaves the calibration run without producing a round. */
    fun discardCalibration() {
        if (mode == Mode.CALIBRATION) {
            stopSensors()
            mode = Mode.NONE
        }
        store.setCalibration(CalibrationRunState.Idle)
    }

    /** Service teardown: unregisters sensors and clears live state of an interrupted session. */
    fun stop() {
        val wasWorkout = mode == Mode.WORKOUT
        val wasCalibration = mode == Mode.CALIBRATION
        val wasMeasure = mode == Mode.MEASURE
        stopSensors()
        routeRequested = false
        routeSegments.clear()
        routeSegment = null
        rawRouteSegments.clear()
        rawRouteSegment = null
        cachedRoute = emptyList()
        cachedRouteCount = 0
        lastLocation = null
        beforeLastLocation = null
        if (wasWorkout) {
            Log.w(TAG, "The workout service stopped while a session was active")
            store.setWorkout(WorkoutState.Idle)
        }
        if (wasCalibration) store.setCalibration(CalibrationRunState.Idle)
        if (wasMeasure) store.setLapMeasure(LapMeasureState.Idle)
        mode = Mode.NONE
        engine = null
        config = null
        measureEngine = null
    }

    private fun handleRaw(raw: Float) {
        val maxDelta = settings.sensitivity.value.maxDelta()
        when (mode) {
            Mode.WORKOUT -> {
                engine?.onCounter(raw, nowMs(), maxDelta)
                publishWorkout(forceNotify = false)
            }

            Mode.CALIBRATION -> {
                addCalibrationSteps(accumulator.onRaw(raw, maxDelta))
            }

            Mode.NONE, Mode.MEASURE -> {
                Unit
            }
        }
    }

    private fun handleDelta(delta: Int) {
        val maxDelta = settings.sensitivity.value.maxDelta()
        when (mode) {
            Mode.WORKOUT -> {
                engine?.onSteps(delta, nowMs(), maxDelta)
                publishWorkout(forceNotify = false)
            }

            Mode.CALIBRATION -> {
                addCalibrationSteps(accumulator.onDelta(delta, maxDelta))
            }

            Mode.NONE, Mode.MEASURE -> {
                Unit
            }
        }
    }

    private fun addCalibrationSteps(delta: Int) {
        if (delta <= 0) return
        calibrationSteps += delta
        publishCalibration(forceNotify = false)
    }

    private fun onTick() {
        when (mode) {
            Mode.WORKOUT -> {
                engine?.onTick(nowMs())
                publishWorkout(forceNotify = false)
            }

            Mode.CALIBRATION -> {
                publishCalibration(forceNotify = false)
            }

            Mode.MEASURE -> {
                measureEngine?.tick(nowMs())
                publishLapMeasure(forceNotify = false)
            }

            Mode.NONE -> {
                Unit
            }
        }
    }

    private fun publishLapMeasure(forceNotify: Boolean) {
        val current = measureEngine ?: return
        val snap = current.snapshot(nowMs())
        val active =
            LapMeasureState.Active(
                elapsedMs = snap.elapsedMs,
                distanceMeters = snap.distanceMeters,
                speedKmh = snap.speedKmh,
                paused = snap.paused,
                pointCount = snap.pointCount,
            )
        store.setLapMeasure(active)
        if (shouldNotify(forceNotify)) notification.notifyLapMeasure(active)
    }

    private fun publishWorkout(forceNotify: Boolean) {
        val current = engine ?: return
        val engineConfig = config ?: return
        val snap = current.snapshot(nowMs())
        val active =
            WorkoutState.Active(
                elapsedMs = snap.elapsedMs,
                steps = snap.steps,
                distanceMeters = snap.distanceMeters,
                speedKmh = snap.speedKmh,
                cadenceSpm = snap.cadenceSpm,
                metersPerMinute = snap.metersPerMinute,
                maxSpeedKmh = snap.maxSpeedKmh,
                paused = snap.paused,
                laps = snap.laps,
                currentLapIndex = snap.currentLapIndex,
                currentLapDurationMs = snap.currentLapDurationMs,
                currentLapDistanceMeters = snap.currentLapDistanceMeters,
                samples = snap.samples,
                kind = engineConfig.kind,
                lapLengthMeters = engineConfig.lapLengthMeters,
                autoLap = engineConfig.autoLap,
                goalLaps = engineConfig.goalLaps,
                goalReached =
                    engineConfig.kind == com.stopokhod.app.core.model.WorkoutKind.LAPS &&
                        engineConfig.goalLaps?.let { snap.laps.size >= it } == true,
                stepLengthCm = engineConfig.stepLengthCm,
                source = engineConfig.source,
                route = currentRoute(),
                advisory = snap.advisory,
            )
        store.setWorkout(active)
        if (shouldNotify(forceNotify)) notification.notifyWorkout(active)
    }

    private fun publishCalibration(forceNotify: Boolean) {
        val elapsed = (nowMs() - calibrationStartMs).coerceAtLeast(0L)
        store.setCalibration(CalibrationRunState.Running(calibrationSteps, elapsed))
        if (shouldNotify(forceNotify)) notification.notifyCalibration(calibrationSteps)
    }

    private fun shouldNotify(force: Boolean): Boolean {
        val current = nowMs()
        if (!force && current - lastNotifyMs < NOTIFY_INTERVAL_MS) return false
        lastNotifyMs = current
        return true
    }

    private fun scheduleTick() {
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, TICK_INTERVAL_MS)
    }

    private fun startLocationUpdates() {
        val detail = settings.routeDetail.value
        routeRecording =
            locationSource.start(
                intervalMs = detail.intervalMs,
                minDistanceMeters = detail.minDistanceMeters,
                handler = handler,
            ) { fix -> handleLocation(fix) }
        if (!routeRecording) {
            Log.w(TAG, "Location updates are unavailable; the route will not be recorded")
        }
    }

    private fun stopLocationUpdates() {
        locationSource.stop()
        routeRecording = false
    }

    private fun handleLocation(fix: LocationFix) {
        when (mode) {
            Mode.WORKOUT -> handleWorkoutLocation(fix)
            Mode.MEASURE -> handleMeasureLocation(fix)
            Mode.NONE, Mode.CALIBRATION -> Unit
        }
    }

    private fun handleMeasureLocation(fix: LocationFix) {
        if (!routeRecording) return
        val current = measureEngine ?: return
        current.addLocation(fix.latitude, fix.longitude, fix.accuracyMeters, nowMs())
        publishLapMeasure(forceNotify = false)
    }

    private fun handleWorkoutLocation(fix: LocationFix) {
        if (!routeRecording) return
        val now = nowMs()
        val elapsed = engine?.snapshot(now)?.elapsedMs ?: return
        val candidate = RoutePoint(fix.latitude, fix.longitude, elapsed, fix.accuracyMeters)
        if (candidate.latitude.isFinite() && candidate.longitude.isFinite()) {
            val raw =
                rawRouteSegment
                    ?: mutableListOf<RoutePoint>().also {
                        rawRouteSegment = it
                        rawRouteSegments += it
                    }
            raw.add(candidate)
        }
        val previous = lastLocation
        if (!acceptLocation(fix, candidate, previous)) return
        val deltaMeters =
            if (previous == null) {
                0f
            } else {
                MapProjection
                    .distanceMeters(previous.latitude, previous.longitude, fix.latitude, fix.longitude)
                    .toFloat()
            }
        val gap = previous != null && RouteGeometry.isGap(previous, candidate)
        val segment =
            routeSegment ?: mutableListOf<RoutePoint>().also {
                routeSegment = it
                routeSegments += it
            }
        segment.add(candidate)
        beforeLastLocation = previous
        lastLocation = candidate
        val speedKmh = if (gap) 0f else gpsSpeedKmh(fix, previous, elapsed, now, deltaMeters)
        lastLocationAtMs = now
        engine?.onGpsSample(if (gap) 0f else deltaMeters, speedKmh, now)
        publishWorkout(forceNotify = false)
    }

    private fun acceptLocation(
        fix: LocationFix,
        candidate: RoutePoint,
        previous: RoutePoint?,
    ): Boolean {
        if (routeCorrectionEnabled) {
            if (!RouteCorrection.isPlausible(beforeLastLocation, previous, candidate, LIVE_CORRECTION_CONFIG)) {
                return false
            }
        } else if (fix.accuracyMeters > MAX_GPS_ACCURACY_METERS) {
            return false
        }
        if (previous == null) return true
        val distance =
            MapProjection
                .distanceMeters(previous.latitude, previous.longitude, fix.latitude, fix.longitude)
                .toFloat()
        return distance >= MIN_GPS_POINT_DISTANCE_METERS
    }

    private fun gpsSpeedKmh(
        fix: LocationFix,
        previous: RoutePoint?,
        elapsed: Long,
        now: Long,
        deltaMeters: Float,
    ): Float {
        if (routeCorrectionEnabled) {
            // Provider speed also carries jamming spikes; derive it from accepted points.
            return if (previous != null && elapsed > previous.elapsedMs) {
                deltaMeters / ((elapsed - previous.elapsedMs) / 1000f) * 3.6f
            } else {
                0f
            }
        }
        val reportedSpeed = fix.speedMps?.takeIf { it.isFinite() && it >= 0f }
        return when {
            reportedSpeed != null -> {
                reportedSpeed * 3.6f
            }

            previous != null && now > lastLocationAtMs -> {
                deltaMeters / ((now - lastLocationAtMs) / 1000f) * 3.6f
            }

            else -> {
                0f
            }
        }
    }

    private fun currentRoute(): List<RoutePoint> {
        val count = routeSegments.sumOf { it.size }
        if (count != cachedRouteCount) {
            cachedRoute = routeSegments.flatten()
            cachedRouteCount = count
        }
        return cachedRoute
    }

    private fun stopSensors() {
        handler.removeCallbacks(tick)
        stopSource()
        stopLocationUpdates()
        stopAccelerometer()
    }

    private fun startAccelerometer() {
        if (!recordAccelerometer) return
        val highFrequency = settings.settings.value.highFrequencyMotionEnabled
        val started =
            accelerometerMonitor.start(handler, highFrequency) { reading ->
                if (mode == Mode.WORKOUT) engine?.onMotionSample(reading)
            }
        if (!started) Log.w(TAG, "Accelerometer is unavailable; workout motion samples are disabled")
    }

    private fun stopAccelerometer() {
        accelerometerMonitor.stop()
    }

    private fun stopSource() {
        source?.stop()
        source = null
    }

    private companion object {
        const val TAG = "WorkoutSession"
        const val TICK_INTERVAL_MS = 500L
        const val NOTIFY_INTERVAL_MS = 1_000L
        const val MAX_GPS_ACCURACY_METERS = 150f
        const val MIN_GPS_POINT_DISTANCE_METERS = 1f
        val LIVE_CORRECTION_CONFIG =
            RouteCorrectionConfig(maxAccuracyMeters = MAX_GPS_ACCURACY_METERS.toDouble())
    }
}
