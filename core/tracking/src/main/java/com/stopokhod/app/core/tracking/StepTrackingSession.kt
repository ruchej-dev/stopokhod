package com.stopokhod.app.core.tracking

import android.app.Service
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import androidx.core.app.ServiceCompat
import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.debug.StepDebugRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.data.tracking.TrackingStateStore
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.TrackingState
import com.stopokhod.app.core.sensor.SensorListener
import com.stopokhod.app.core.tracking.di.TrackingEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * One tracking session inside [StepCounterService]: permission, foreground notification, sensor
 * thread, step source and buffering.
 *
 * The service stays a thin lifecycle shell; all sensor work happens on the dedicated thread and
 * the service itself knows no sensor types (docs/AUDIT.md O1, R3.3, R3.4).
 */
internal class StepTrackingSession(
    private val service: Service,
    private val dependencies: TrackingEntryPoint,
    private val scope: CoroutineScope,
) {
    private var sensorHandler: Handler? = null
    private val sensorThread: HandlerThread by lazy {
        HandlerThread(SENSOR_THREAD_NAME).apply { start() }
    }
    private val steps: StepRepository get() = dependencies.stepRepository()
    private val settings: SettingsRepository get() = dependencies.settingsRepository()
    private val stateStore: TrackingStateStore get() = dependencies.trackingStateStore()
    private val debug: StepDebugRepository get() = dependencies.stepDebugRepository()
    private val notification by lazy { StepNotification(service) }
    private val buffer: StepBuffer by lazy {
        StepBuffer(
            flush = { delta -> steps.addSteps(delta, sensitivity()) },
            notify = { notification.notify(steps.today.value.steps) },
        )
    }
    private val recorder: StepRecorder by lazy { StepRecorder(steps, ::sensitivity, buffer, debug) }
    private var sources: StepSourceController? = null
    private var debugMotionListener: SensorListener? = null

    val isActive: Boolean get() = sources != null

    /** Sets up the session; returns false when the service has to stop itself. */
    fun start(): Boolean {
        notification.createChannel()
        if (!TrackingPermissions.hasActivityRecognition(service)) {
            Log.w(TAG, "ACTIVITY_RECOGNITION is not granted; tracking is not started")
            stateStore.set(TrackingState.PermissionRequired)
            return false
        }
        val handler = Handler(sensorThread.looper)
        sensorHandler = handler
        val failure = service.startTrackingForeground(notification, steps.today.value.steps)
        if (failure != null) {
            stateStore.set(TrackingState.Failed(failure))
            return false
        }
        val controller =
            StepSourceController(
                createSource = { sensitivity, handler, output ->
                    dependencies.stepSourceFactory().create(sensitivity, handler, output)
                },
                sensitivity = ::sensitivity,
                handler = handler,
                output = recorder,
                onActiveSource = { type ->
                    stateStore.set(type?.let(TrackingState::Running) ?: TrackingState.NoSensor)
                },
            )
        sources = controller
        handler.post { if (!controller.arm()) service.stopSelf() }
        // Sensitivity changed: the accelerometer detector thresholds have to be rebuilt.
        scope.launch {
            settings.sensitivity.drop(1).collect { handler.post { controller.rearmIfAccelerometer() } }
        }
        // Debug mode records accelerometer motion next to the step events so the report can tell
        // "steps while the phone lay still" from real walking.
        scope.launch {
            debug.state
                .map { it.enabled }
                .distinctUntilChanged()
                .collect { enabled -> handler.post { if (enabled) startDebugMotion(handler) else stopDebugMotion() } }
        }
        return true
    }

    fun stop() {
        stopDebugMotion()
        sources?.stop()
        sources = null
        ServiceCompat.stopForeground(service, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (stateStore.state.value is TrackingState.Running) stateStore.set(TrackingState.Idle)
        sensorHandler?.let { handler ->
            // quitSafely() runs already queued work, so the final flush is not lost.
            handler.post { buffer.flushNow() }
            sensorThread.quitSafely()
        }
    }

    private fun startDebugMotion(handler: Handler) {
        if (debugMotionListener != null) return
        val listener =
            SensorListener { _, values ->
                if (values.size < ACCELEROMETER_AXES) return@SensorListener
                val magnitude = sqrt(values[0] * values[0] + values[1] * values[1] + values[2] * values[2])
                debug.recordMotion(abs(magnitude - GRAVITY_MPS2))
            }
        val registered =
            dependencies.sensorGateway().register(
                listener,
                Sensor.TYPE_ACCELEROMETER,
                SensorManager.SENSOR_DELAY_NORMAL,
                handler,
            )
        if (registered) {
            debugMotionListener = listener
        } else {
            Log.w(TAG, "Accelerometer is not available for debug motion recording")
        }
    }

    private fun stopDebugMotion() {
        debugMotionListener?.let { listener -> dependencies.sensorGateway().unregister(listener) }
        debugMotionListener = null
    }

    private fun sensitivity(): Sensitivity = settings.sensitivity.value

    private companion object {
        const val TAG = "StepCounterService"
        const val SENSOR_THREAD_NAME = "step-sensors"
        const val ACCELEROMETER_AXES = 3
        const val GRAVITY_MPS2 = 9.81f
    }
}
