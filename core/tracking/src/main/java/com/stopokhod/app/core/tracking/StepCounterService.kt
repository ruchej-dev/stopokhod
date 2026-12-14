package com.stopokhod.app.core.tracking

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.Log
import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepSourceType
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
 * dedicated [HandlerThread] (docs/AUDIT.md O1).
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
            steps.setActiveSource(StepSourceType.NONE)
            stopSelf()
            return
        }

        val handler = Handler(sensorThread.looper)
        sensorHandler = handler
        if (!startTrackingForeground(notification, steps.today.value.steps)) {
            stopSelf()
            return
        }
        val controller =
            StepSourceController(
                sources = dependencies.stepSourceFactory(),
                sensitivity = ::sensitivity,
                handler = handler,
                output = recorder,
                onActiveSource = { type -> steps.setActiveSource(type ?: StepSourceType.NONE) },
            )
        sources = controller
        handler.post {
            if (!controller.arm()) stopSelf()
        }
        // Sensitivity changed: the accelerometer detector thresholds have to be rebuilt.
        scope.launch {
            settings.sensitivity.drop(1).collect {
                handler.post { controller.rearmIfAccelerometer() }
            }
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int = START_STICKY

    private fun sensitivity(): Sensitivity = settings.sensitivity.value

    override fun onDestroy() {
        scope.cancel()
        sources?.stop()
        sources = null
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

        fun start(context: Context) {
            val intent = Intent(context, StepCounterService::class.java)
            androidx.core.content.ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, StepCounterService::class.java))
        }
    }
}
