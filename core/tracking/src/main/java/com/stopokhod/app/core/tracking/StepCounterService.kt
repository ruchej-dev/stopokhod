package com.stopokhod.app.core.tracking

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.sensor.AccelerometerStepDetector
import com.stopokhod.app.core.sensor.DeviceCapabilities
import com.stopokhod.app.core.tracking.di.TrackingEntryPoint
import dagger.hilt.EntryPoints
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.text.NumberFormat

/**
 * Foreground service that keeps the sensor listener alive while the app is in the background.
 *
 * Uses the most accurate source available: step counter → step detector → accelerometer.
 * All sensor work (filtering, buffering, persistence) runs on a dedicated [HandlerThread];
 * nothing here touches the main thread (docs/AUDIT.md O1).
 */
class StepCounterService :
    Service(),
    SensorEventListener {
    private val sensorManager: SensorManager
        get() = getSystemService(SENSOR_SERVICE) as SensorManager
    private val notificationManager: NotificationManager
        get() = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
    private val capabilities: DeviceCapabilities by lazy { DeviceCapabilities.from(sensorManager) }
    private var sensorHandler: Handler? = null

    private val sensorThread: HandlerThread by lazy {
        HandlerThread(SENSOR_THREAD_NAME).apply { start() }
    }

    // Fields below are only mutated on the sensor thread.
    private var sourceType = StepSourceType.NONE
    private var sensor: Sensor? = null
    private var accelerometerDetector: AccelerometerStepDetector? = null
    private var pendingSteps = 0
    private var lastFlushAt = 0L
    private var lastNotifiedAt = 0L
    private var lastNotifiedSteps = -1

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val dependencies: TrackingEntryPoint by lazy {
        EntryPoints.get(applicationContext, TrackingEntryPoint::class.java)
    }
    private val steps: StepRepository get() = dependencies.stepRepository()
    private val settings: SettingsRepository get() = dependencies.settingsRepository()

    override fun onCreate() {
        super.onCreate()
        if (!TrackingPermissions.hasActivityRecognition(this)) {
            Log.w(TAG, "ACTIVITY_RECOGNITION is not granted; tracking is not started")
            steps.setActiveSource(StepSourceType.NONE)
            stopSelf()
            return
        }

        val handler = Handler(sensorThread.looper)
        sensorHandler = handler
        createChannel()

        val type =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
            } else {
                0
            }
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(steps.today.value.steps),
                type,
            )
        } catch (e: SecurityException) {
            Log.e(TAG, "Missing permission to start a health foreground service", e)
            stopSelf()
            return
        } catch (e: IllegalStateException) {
            // Android 12+: background starts can be rejected by the system.
            Log.e(TAG, "The system rejected the foreground service start", e)
            stopSelf()
            return
        }

        handler.post {
            if (!registerBestSource()) {
                Log.w(TAG, "No usable step source: ${capabilities.bestSource}")
                steps.setActiveSource(StepSourceType.NONE)
                stopSelf()
            }
        }

        // Sensitivity changed: rebuild the accelerometer detector with new thresholds.
        scope.launch {
            settings.sensitivity.drop(1).collect {
                handler.post {
                    if (sourceType == StepSourceType.ACCELEROMETER) registerBestSource()
                }
            }
        }
    }

    private fun registerBestSource(): Boolean {
        sensor?.let { sensorManager.unregisterListener(this, it) }
        sensor = null
        accelerometerDetector = null

        val sensitivity = sensitivity()
        sourceType = capabilities.bestSource
        steps.setActiveSource(sourceType)

        val target: Sensor? =
            when (sourceType) {
                StepSourceType.STEP_COUNTER -> {
                    sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
                }

                StepSourceType.STEP_DETECTOR -> {
                    sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
                }

                StepSourceType.ACCELEROMETER -> {
                    sensorManager
                        .getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
                        ?.also {
                            accelerometerDetector =
                                AccelerometerStepDetector(
                                    threshold = sensitivity.accelThreshold(),
                                    minIntervalMs = sensitivity.minStepIntervalMs(),
                                )
                        }
                }

                StepSourceType.NONE -> {
                    null
                }
            }

        val chosen = target ?: return false
        sensor = chosen

        // The accelerometer needs frequent sampling, hardware step sensors do not.
        val samplingPeriodUs =
            if (sourceType == StepSourceType.ACCELEROMETER) {
                ACCELEROMETER_PERIOD_US
            } else {
                SensorManager.SENSOR_DELAY_NORMAL
            }

        Log.i(TAG, "Step source: ${sourceType.name} (${chosen.name})")
        return sensorManager.registerListener(this, chosen, samplingPeriodUs, sensorHandler)
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int = START_STICKY

    override fun onSensorChanged(event: SensorEvent) {
        if (BuildConfig.DEBUG) {
            check(Looper.myLooper() != Looper.getMainLooper()) {
                "Sensor callbacks must not run on the main thread"
            }
        }

        when (sourceType) {
            // Cumulative counter: about one event per minute, persist it right away.
            StepSourceType.STEP_COUNTER -> {
                val counted = steps.onRawCounter(event.values[0], sensitivity())
                notifyIfDue(counted)
            }

            StepSourceType.STEP_DETECTOR -> {
                onBufferedStep()
            }

            StepSourceType.ACCELEROMETER -> {
                val detected =
                    accelerometerDetector?.onSample(
                        timestampMs = event.timestamp / 1_000_000L,
                        x = event.values[0],
                        y = event.values[1],
                        z = event.values[2],
                    ) == true
                if (detected) onBufferedStep()
            }

            StepSourceType.NONE -> {
                // Nothing to do: the service stops itself when no source is available.
            }
        }
    }

    /**
     * Accumulates single steps in memory and writes them in batches.
     * Per-step `SharedPreferences` writes were the main source of jank and battery drain (O2).
     */
    private fun onBufferedStep() {
        pendingSteps += 1
        val now = SystemClock.elapsedRealtime()
        val notifyDue =
            now - lastNotifiedAt >= NOTIFY_INTERVAL_MS || pendingSteps >= NOTIFY_STEP_DELTA
        val flushDue = now - lastFlushAt >= FLUSH_INTERVAL_MS

        if (notifyDue || flushDue) {
            flushPending(force = notifyDue)
            if (notifyDue) notifyIfDue(steps.today.value.steps)
        }
    }

    private fun flushPending(force: Boolean) {
        if (pendingSteps == 0) return
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastFlushAt < FLUSH_INTERVAL_MS) return

        val batch = pendingSteps
        pendingSteps = 0
        lastFlushAt = now
        steps.addSteps(batch, sensitivity())
    }

    private fun notifyIfDue(steps: Int) {
        val now = SystemClock.elapsedRealtime()
        val due =
            now - lastNotifiedAt >= NOTIFY_INTERVAL_MS ||
                steps - lastNotifiedSteps >= NOTIFY_STEP_DELTA
        if (!due) return

        lastNotifiedAt = now
        lastNotifiedSteps = steps
        notificationManager.notify(NOTIFICATION_ID, buildNotification(steps))
    }

    private fun sensitivity(): Sensitivity = settings.sensitivity.value

    override fun onAccuracyChanged(
        sensor: Sensor?,
        accuracy: Int,
    ) = Unit

    override fun onDestroy() {
        scope.cancel()
        sensorManager.unregisterListener(this)
        sensorHandler?.let { handler ->
            // quitSafely() runs already queued work, so the final flush is not lost.
            handler.post { flushPending(force = true) }
            sensorThread.quitSafely()
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_description)
                setShowBadge(false)
            }
        notificationManager.createNotificationChannel(channel)
    }

    private fun buildNotification(steps: Int): Notification {
        // Launch through the launcher intent so the module does not depend on the app's Activity.
        val openAppIntent =
            packageManager
                .getLaunchIntentForPackage(packageName)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val openApp =
            openAppIntent?.let {
                PendingIntent.getActivity(
                    this,
                    0,
                    it,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            }

        val stepsText =
            resources.getQuantityString(
                R.plurals.steps_count_today,
                steps,
                NumberFormat.getIntegerInstance(resources.configuration.locales[0]).format(steps),
            )

        val builder =
            NotificationCompat
                .Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_steps)
                .setContentTitle(getString(R.string.notification_title))
                .setContentText(stepsText)
                .setOngoing(true)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
        if (openApp != null) builder.setContentIntent(openApp)
        return builder.build()
    }

    companion object {
        private const val TAG = "StepCounterService"
        private const val SENSOR_THREAD_NAME = "step-sensors"
        private const val CHANNEL_ID = "step_counter"
        private const val NOTIFICATION_ID = 1001
        private const val NOTIFY_INTERVAL_MS = 30_000L
        private const val NOTIFY_STEP_DELTA = 100
        private const val FLUSH_INTERVAL_MS = 3_000L
        private const val ACCELEROMETER_PERIOD_US = 20_000

        fun start(context: Context) {
            val intent = Intent(context, StepCounterService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, StepCounterService::class.java))
        }
    }
}
