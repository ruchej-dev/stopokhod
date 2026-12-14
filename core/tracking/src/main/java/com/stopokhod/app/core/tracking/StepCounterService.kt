package com.stopokhod.app.core.tracking

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.data.tracking.TrackingStateStore
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.TrackingState
import com.stopokhod.app.core.tracking.di.TrackingEntryPoint
import dagger.hilt.EntryPoints
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * Foreground service that keeps the sensor listener alive in the background.
 *
 * It knows no sensor types: the factory picks a strategy and the service forwards its output on a
 * dedicated [HandlerThread] (docs/AUDIT.md O1, R3.3, R3.4).
 */
class StepCounterService : Service() {
    private var sensorHandler: Handler? = null
    private val sensorThread: HandlerThread by lazy {
        HandlerThread(SENSOR_THREAD_NAME).apply { start() }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val dependencies: TrackingEntryPoint by lazy {
        EntryPoints.get(applicationContext, TrackingEntryPoint::class.java)
    }
    private val steps: StepRepository get() = dependencies.stepRepository()
    private val settings: SettingsRepository get() = dependencies.settingsRepository()
    private val stateStore: TrackingStateStore get() = dependencies.trackingStateStore()
    private val notification: StepNotification by lazy { StepNotification(this) }
    private val buffer: StepBuffer by lazy {
        StepBuffer(
            flush = { delta -> steps.addSteps(delta, sensitivity()) },
            notify = { notification.notify(steps.today.value.steps) },
        )
    }
    private val recorder: StepRecorder by lazy {
        StepRecorder(steps, ::sensitivity, buffer)
    }
    private var sources: StepSourceController? = null

    override fun onCreate() {
        super.onCreate()
        notification.createChannel()
        if (!TrackingPermissions.hasActivityRecognition(this)) {
            Log.w(TAG, "ACTIVITY_RECOGNITION is not granted; tracking is not started")
            stateStore.set(TrackingState.PermissionRequired)
            stopSelf()
            return
        }
        val handler = Handler(sensorThread.looper)
        sensorHandler = handler
        val failure = startTrackingForeground(notification, steps.today.value.steps)
        if (failure != null) {
            stateStore.set(TrackingState.Failed(failure))
            stopSelf()
            return
        }
        val controller =
            StepSourceController(
                sources = dependencies.stepSourceFactory(),
                sensitivity = ::sensitivity,
                handler = handler,
                output = recorder,
                onActiveSource = { type ->
                    stateStore.set(type?.let(TrackingState::Running) ?: TrackingState.NoSensor)
                },
            )
        sources = controller
        handler.post { if (!controller.arm()) stopSelf() }
        // Sensitivity changed: the accelerometer detector thresholds have to be rebuilt.
        scope.launch {
            settings.sensitivity.drop(1).collect { handler.post { controller.rearmIfAccelerometer() } }
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (intent?.action == ACTION_STOP) {
            scope.launch {
                settings.setTrackingPaused(true)
                stateStore.set(TrackingState.Stopped)
                stopTracking()
            }
            return START_NOT_STICKY
        }
        // Idempotent: a repeated start intent keeps the existing session untouched.
        return if (sources != null) START_STICKY else START_NOT_STICKY
    }

    private fun stopTracking() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun sensitivity(): Sensitivity = settings.sensitivity.value

    override fun onDestroy() {
        scope.cancel()
        sources?.stop()
        sources = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (stateStore.state.value is TrackingState.Running) stateStore.set(TrackingState.Idle)
        sensorHandler?.let { handler ->
            // quitSafely() runs already queued work, so the final flush is not lost.
            handler.post { buffer.flushNow() }
            sensorThread.quitSafely()
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "StepCounterService"
        private const val SENSOR_THREAD_NAME = "step-sensors"
        const val ACTION_STOP = "com.stopokhod.app.action.STOP_TRACKING"

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, StepCounterService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, StepCounterService::class.java))
        }
    }
}
