package com.stopokhod.app.core.workout

import android.os.Handler
import android.os.SystemClock
import android.util.Log
import com.stopokhod.app.core.data.WorkoutRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.CalibrationRunState
import com.stopokhod.app.core.model.MapProjection
import com.stopokhod.app.core.model.RoutePoint
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepAccumulator
import com.stopokhod.app.core.model.TrackingFailure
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
    private val hasLocationPermission: () -> Boolean,
    private val nowMs: () -> Long = SystemClock::elapsedRealtime,
    private val wallNowMs: () -> Long = System::currentTimeMillis,
) {
    private enum class Mode { NONE, WORKOUT, CALIBRATION }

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
    private var accumulator = StepAccumulator()
    private var calibrationSteps = 0
    private var calibrationStartMs = 0L
    private var lastNotifyMs = 0L
    private val routePoints = mutableListOf<RoutePoint>()
    private var lastLocation: RoutePoint? = null
    private var lastLocationAtMs = 0L
    private var routeRequested = false
    private var routeRecording = false
    private var useGpsDistance = false

    val isActive: Boolean get() = mode != Mode.NONE

    val isWorkout: Boolean get() = mode == Mode.WORKOUT

    fun startWorkout(plan: WorkoutPlan): Boolean {
        if (mode != Mode.NONE) return false
        val created = createSource(settings.sensitivity.value, handler, output)
        if (created == null || !created.start()) {
            Log.w(TAG, "No usable step source for the workout")
            store.setWorkout(WorkoutState.Failed(TrackingFailure.NO_SENSOR))
            return false
        }
        useGpsDistance = plan.kind == WorkoutKind.FREE && plan.recordRoute && plan.useGpsDistance
        val engineConfig =
            WorkoutEngine.Config(
                stepLengthCm = settings.stepLength.value.centimeters,
                source = created.type,
                kind = plan.kind,
                lapLengthMeters = plan.lapLengthMeters,
                autoLap = plan.autoLap,
                goalLaps = plan.goalLaps,
                useGpsDistance = useGpsDistance,
            )
        source = created
        config = engineConfig
        engine = WorkoutEngine(engineConfig, startedAtEpochMs = wallNowMs(), nowMs = nowMs())
        mode = Mode.WORKOUT
        lastNotifyMs = 0L
        routePoints.clear()
        lastLocation = null
        routeRequested = plan.recordRoute && hasLocationPermission()
        if (routeRequested) startLocationUpdates()
        publishWorkout(forceNotify = true)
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
        publishWorkout(forceNotify = true)
    }

    fun lap() {
        if (mode != Mode.WORKOUT) return
        engine?.addLap(nowMs()) ?: return
        publishWorkout(forceNotify = true)
    }

    fun finish() {
        if (mode != Mode.WORKOUT) return
        val current = engine ?: return
        val finished = current.finish(nowMs(), wallNowMs())
        stopSensors()
        val session = finished.copy(route = routePoints.toList())
        val hasRoute = routePoints.size > 1
        mode = Mode.NONE
        engine = null
        config = null
        routeRequested = false
        routePoints.clear()
        lastLocation = null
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
        stopSensors()
        routeRequested = false
        routePoints.clear()
        lastLocation = null
        if (wasWorkout) {
            Log.w(TAG, "The workout service stopped while a session was active")
            store.setWorkout(WorkoutState.Idle)
        }
        if (wasCalibration) store.setCalibration(CalibrationRunState.Idle)
        mode = Mode.NONE
        engine = null
        config = null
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

            Mode.NONE -> {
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

            Mode.NONE -> {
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

            Mode.NONE -> {
                Unit
            }
        }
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
        if (mode != Mode.WORKOUT || !routeRecording) return
        if (fix.accuracyMeters > MAX_GPS_ACCURACY_METERS) return
        val now = nowMs()
        val elapsed = engine?.snapshot(now)?.elapsedMs ?: return
        val previous = lastLocation
        val deltaMeters =
            if (previous == null) {
                0f
            } else {
                MapProjection
                    .distanceMeters(previous.latitude, previous.longitude, fix.latitude, fix.longitude)
                    .toFloat()
            }
        if (previous != null && deltaMeters < MIN_GPS_POINT_DISTANCE_METERS) return
        val point = RoutePoint(fix.latitude, fix.longitude, elapsed, fix.accuracyMeters)
        routePoints.add(point)
        lastLocation = point
        val reportedSpeed = fix.speedMps?.takeIf { it.isFinite() && it >= 0f }
        val speedKmh =
            when {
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
        lastLocationAtMs = now
        engine?.onGpsSample(deltaMeters, speedKmh, now)
        publishWorkout(forceNotify = false)
    }

    private fun stopSensors() {
        handler.removeCallbacks(tick)
        stopSource()
        stopLocationUpdates()
    }

    private fun stopSource() {
        source?.stop()
        source = null
    }

    private companion object {
        const val TAG = "WorkoutSession"
        const val TICK_INTERVAL_MS = 500L
        const val NOTIFY_INTERVAL_MS = 1_000L
        const val MAX_GPS_ACCURACY_METERS = 80f
        const val MIN_GPS_POINT_DISTANCE_METERS = 1f
    }
}
