package com.stopokhod.app.core.workout

import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import com.stopokhod.app.core.model.CalibrationRunState
import com.stopokhod.app.core.model.LapMeasureState
import com.stopokhod.app.core.model.TrackingFailure
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutPlan
import com.stopokhod.app.core.model.WorkoutState
import dagger.hilt.EntryPoints
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * Foreground service of an active workout or step length calibration round.
 *
 * The service is only alive while a session runs: sensors are unregistered and the foreground
 * notification is removed as soon as the user finishes, pauses or stops counting.
 */
@Suppress("TooManyFunctions")
class WorkoutService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val entryPoint: WorkoutEntryPoint by lazy {
        EntryPoints.get(applicationContext, WorkoutEntryPoint::class.java)
    }
    private val notification by lazy { WorkoutNotification(this) }
    private val sensorThreadHolder =
        lazy { HandlerThread(SENSOR_THREAD_NAME).apply { start() } }
    private val sensorHandler by lazy { Handler(sensorThreadHolder.value.looper) }
    private val locationSource by lazy { AndroidLocationSource(applicationContext) }
    private val accelerometerMonitor by lazy { AndroidAccelerometerMonitor(applicationContext) }
    private val sessionHolder =
        lazy {
            WorkoutSession(
                settings = entryPoint.settingsRepository(),
                workouts = entryPoint.workoutRepository(),
                store = entryPoint.workoutStateStore(),
                createSource = { sensitivity, handler, output ->
                    entryPoint.stepSourceFactory().create(sensitivity, handler, output)
                },
                handler = sensorHandler,
                notification = notification,
                persistScope = entryPoint.applicationScope(),
                locationSource = locationSource,
                accelerometerMonitor = accelerometerMonitor,
                hasLocationPermission = { WorkoutPermissions.hasPreciseLocation(applicationContext) },
            )
        }
    private val session: WorkoutSession get() = sessionHolder.value

    override fun onCreate() {
        super.onCreate()
        notification.createChannel()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        handleIntent(intent)
        return START_NOT_STICKY
    }

    private fun handleIntent(intent: Intent?) {
        when (intent?.action) {
            WorkoutIntents.ACTION_START -> startWorkout(intent)
            WorkoutIntents.ACTION_START_CALIBRATION -> startCalibration()
            WorkoutIntents.ACTION_STOP_CALIBRATION -> stopCalibration()
            WorkoutIntents.ACTION_CANCEL_CALIBRATION -> cancelCalibration()
            WorkoutIntents.ACTION_START_LAP_MEASURE -> startLapMeasure()
            WorkoutIntents.ACTION_CANCEL_LAP_MEASURE -> cancelLapMeasure()
            else -> handleSessionAction(intent?.action)
        }
    }

    private fun handleSessionAction(action: String?) {
        when (action) {
            WorkoutIntents.ACTION_PAUSE -> withActiveSession(session::pause)
            WorkoutIntents.ACTION_RESUME -> withActiveSession(session::resume)
            WorkoutIntents.ACTION_LAP -> withActiveSession(session::lap)
            WorkoutIntents.ACTION_FINISH -> finishSession()
            WorkoutIntents.ACTION_PAUSE_LAP_MEASURE -> withActiveSession(session::pauseLapMeasurement)
            WorkoutIntents.ACTION_RESUME_LAP_MEASURE -> withActiveSession(session::resumeLapMeasurement)
            WorkoutIntents.ACTION_FINISH_LAP_MEASURE -> finishLapMeasure()
            else -> stopSelf()
        }
    }

    override fun onDestroy() {
        if (sessionHolder.isInitialized()) sessionHolder.value.stop()
        scope.cancel()
        if (sensorThreadHolder.isInitialized()) sensorThreadHolder.value.quitSafely()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startWorkout(intent: Intent) {
        if (session.isActive) return
        val plan = parsePlan(intent)
        val withLocation = plan.recordRoute && WorkoutPermissions.hasPreciseLocation(this)
        val failure = startWorkoutForeground(notification.buildWorkout(null), withLocation)
        if (failure != null) {
            entryPoint.workoutStateStore().setWorkout(WorkoutState.Failed(failure))
            stopForegroundAndSelf()
            return
        }
        if (!session.startWorkout(plan)) stopForegroundAndSelf()
    }

    private fun parsePlan(intent: Intent): WorkoutPlan {
        val kindName = intent.getStringExtra(WorkoutIntents.EXTRA_KIND)
        val kind = WorkoutKind.entries.firstOrNull { it.name == kindName } ?: WorkoutKind.FREE
        val lapLength =
            intent
                .getFloatExtra(WorkoutIntents.EXTRA_LAP_LENGTH_METERS, WorkoutIntents.NO_AUTO_LAP)
                .takeIf { it > 0f && kind == WorkoutKind.LAPS }
        val goal =
            intent
                .getIntExtra(WorkoutIntents.EXTRA_GOAL_LAPS, WorkoutIntents.NO_GOAL_LAPS)
                .takeIf { it > 0 && kind == WorkoutKind.LAPS }
        return WorkoutPlan(
            kind = kind,
            lapLengthMeters = lapLength,
            autoLap = kind == WorkoutKind.LAPS && intent.getBooleanExtra(WorkoutIntents.EXTRA_AUTO_LAP, false),
            goalLaps = goal,
            recordRoute = intent.getBooleanExtra(WorkoutIntents.EXTRA_RECORD_ROUTE, false),
            useGpsDistance =
                kind == WorkoutKind.FREE &&
                    intent.getBooleanExtra(WorkoutIntents.EXTRA_USE_GPS_DISTANCE, false),
        )
    }

    private fun startLapMeasure() {
        if (session.isActive) return
        val failure =
            startWorkoutForeground(
                notification = notification.buildLapMeasure(null),
                withLocation = true,
                withHealth = false,
            )
        if (failure != null) {
            entryPoint.workoutStateStore().setLapMeasure(LapMeasureState.Failed(failure))
            stopForegroundAndSelf()
            return
        }
        if (!session.startLapMeasurement()) stopForegroundAndSelf()
    }

    private fun finishLapMeasure() {
        if (!session.isActive || !session.isMeasure) {
            stopSelf()
            return
        }
        session.finishLapMeasurement()
        stopForegroundAndSelf()
    }

    private fun cancelLapMeasure() {
        session.discardLapMeasurement()
        stopForegroundAndSelf()
    }

    private fun startCalibration() {
        if (session.isActive) return
        val failure = startWorkoutForeground(notification.buildCalibration(0), withLocation = false)
        if (failure != null) {
            entryPoint.workoutStateStore().setCalibration(CalibrationRunState.Failed(failure))
            stopForegroundAndSelf()
            return
        }
        if (!session.startCalibration()) stopForegroundAndSelf()
    }

    private fun withActiveSession(action: () -> Unit) {
        if (session.isActive) action() else stopSelf()
    }

    private fun finishSession() {
        when {
            !session.isActive -> {
                stopSelf()
            }

            session.isWorkout -> {
                session.finish()
                stopForegroundAndSelf()
            }

            session.isMeasure -> {
                session.finishLapMeasurement()
                stopForegroundAndSelf()
            }

            else -> {
                stopCalibration()
            }
        }
    }

    private fun stopCalibration() {
        if (session.isActive) session.stopCalibration() else Log.w(TAG, "No calibration run to stop")
        stopForegroundAndSelf()
    }

    private fun cancelCalibration() {
        session.discardCalibration()
        stopForegroundAndSelf()
    }

    private fun stopForegroundAndSelf() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        private const val SENSOR_THREAD_NAME = "workout-sensors"
    }
}

private const val TAG = "WorkoutService"
