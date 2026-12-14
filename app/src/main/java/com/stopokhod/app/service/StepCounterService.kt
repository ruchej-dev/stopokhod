package com.stopokhod.app.service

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
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.stopokhod.app.R
import com.stopokhod.app.StopokhodApplication
import com.stopokhod.app.data.DeviceCapabilities
import com.stopokhod.app.data.Sensitivity
import com.stopokhod.app.data.StepSourceType
import com.stopokhod.app.sensor.AccelerometerStepDetector
import com.stopokhod.app.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * Foreground-сервис: держит слушатель датчиков живым, когда приложение свёрнуто.
 *
 * Работает с тем, что есть в телефоне, в порядке точности:
 * счётчик шагов → детектор шагов → акселерометр (расчёт по ускорению).
 */
class StepCounterService :
    Service(),
    SensorEventListener {
    private lateinit var sensorManager: SensorManager
    private lateinit var notificationManager: NotificationManager
    private lateinit var capabilities: DeviceCapabilities

    private var sourceType = StepSourceType.NONE
    private var sensor: Sensor? = null
    private var accelerometerDetector: AccelerometerStepDetector? = null

    private var lastNotifiedAt = 0L
    private var lastNotifiedSteps = -1

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val app: StopokhodApplication get() = application as StopokhodApplication

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        createChannel()

        val type = if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else 0
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(0), type)
        } catch (e: Exception) {
            // Android 14+: запуск FGS из фона без исключения бросает исключение.
            Log.e(TAG, "Не удалось перейти в foreground", e)
            stopSelf()
            return
        }

        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        capabilities = DeviceCapabilities.from(sensorManager)

        if (!registerBestSource()) {
            Log.w(TAG, "Нет подходящего датчика шагов: ${capabilities.bestSource.title}")
            app.stepRepository.setActiveSource(StepSourceType.NONE)
            stopSelf()
            return
        }

        // Чувствительность поменяли — пересоздаём детектор по акселерометру.
        scope.launch {
            app.settingsRepository.sensitivity.drop(1).collect {
                if (sourceType == StepSourceType.ACCELEROMETER) registerBestSource()
            }
        }
    }

    private fun registerBestSource(): Boolean {
        sensor?.let { sensorManager.unregisterListener(this, it) }
        sensor = null
        accelerometerDetector = null

        val sensitivity = app.settingsRepository.sensitivity.value
        sourceType = capabilities.bestSource
        app.stepRepository.setActiveSource(sourceType)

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
                                    threshold = Sensitivity.accelThreshold(sensitivity),
                                    minIntervalMs = Sensitivity.minStepIntervalMs(sensitivity),
                                )
                        }
                }

                StepSourceType.NONE -> {
                    null
                }
            }

        val chosen = target ?: return false
        sensor = chosen

        // Акселерометру нужен частый опрос, аппаратным датчикам — обычный.
        val samplingPeriodUs =
            if (sourceType == StepSourceType.ACCELEROMETER) {
                ACCELEROMETER_PERIOD_US
            } else {
                SensorManager.SENSOR_DELAY_NORMAL
            }

        Log.i(TAG, "Источник шагов: ${sourceType.title} (${chosen.name})")
        return sensorManager.registerListener(this, chosen, samplingPeriodUs)
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int = START_STICKY

    override fun onSensorChanged(event: SensorEvent) {
        val sensitivity = app.settingsRepository.sensitivity.value
        val steps: Int? =
            when (sourceType) {
                StepSourceType.STEP_COUNTER -> {
                    app.stepRepository.onRawCounter(event.values[0], sensitivity)
                }

                StepSourceType.STEP_DETECTOR -> {
                    app.stepRepository.addSteps(1, sensitivity)
                }

                StepSourceType.ACCELEROMETER -> {
                    val detector = accelerometerDetector
                    val detected =
                        detector?.onSample(
                            timestampMs = event.timestamp / 1_000_000L,
                            x = event.values[0],
                            y = event.values[1],
                            z = event.values[2],
                        ) == true
                    if (detected) app.stepRepository.addSteps(1, sensitivity) else null
                }

                StepSourceType.NONE -> {
                    null
                }
            }
        if (steps == null) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastNotifiedAt >= NOTIFY_INTERVAL_MS || steps - lastNotifiedSteps >= 100) {
            lastNotifiedAt = now
            lastNotifiedSteps = steps
            notificationManager.notify(NOTIFICATION_ID, buildNotification(steps))
        }
    }

    override fun onAccuracyChanged(
        sensor: Sensor?,
        accuracy: Int,
    ) = Unit

    override fun onDestroy() {
        scope.cancel()
        if (::sensorManager.isInitialized) sensorManager.unregisterListener(this)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                "Подсчёт шагов",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Уведомление о работе Стопохода"
                setShowBadge(false)
            }
        notificationManager.createNotificationChannel(channel)
    }

    private fun buildNotification(steps: Int): Notification {
        val openApp =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

        return NotificationCompat
            .Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_steps)
            .setContentTitle("Стопоход")
            .setContentText("$steps шагов сегодня")
            .setContentIntent(openApp)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    companion object {
        private const val TAG = "StepCounterService"
        private const val CHANNEL_ID = "step_counter"
        private const val NOTIFICATION_ID = 1001
        private const val NOTIFY_INTERVAL_MS = 30_000L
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
