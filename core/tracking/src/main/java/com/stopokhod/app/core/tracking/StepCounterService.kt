package com.stopokhod.app.core.tracking

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.stopokhod.app.core.data.diagnostics.CrashComponent
import com.stopokhod.app.core.data.diagnostics.CrashContext
import com.stopokhod.app.core.model.TrackingState
import com.stopokhod.app.core.tracking.di.TrackingEntryPoint
import dagger.hilt.EntryPoints
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service shell for step tracking.
 *
 * The session owns the sensor thread and source strategy; the service only translates lifecycle
 * callbacks and the notification Stop action (docs/REFACTOR_PLAN.md R3.3, R3.4).
 */
class StepCounterService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val dependencies: TrackingEntryPoint by lazy {
        EntryPoints.get(applicationContext, TrackingEntryPoint::class.java)
    }
    private val session: StepTrackingSession by lazy {
        StepTrackingSession(this, dependencies, scope)
    }

    override fun onCreate() {
        super.onCreate()
        CrashContext.mark(CrashComponent.SERVICE)
        if (!session.start()) stopSelf()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (intent?.action == ACTION_STOP) {
            scope.launch {
                dependencies.settingsRepository().setTrackingPaused(true)
                dependencies.trackingStateStore().set(TrackingState.Stopped)
                stopTracking()
            }
            return START_NOT_STICKY
        }
        // Idempotent: a repeated start intent keeps the existing session untouched.
        return if (session.isActive) START_STICKY else START_NOT_STICKY
    }

    private fun stopTracking() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        session.stop()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.stopokhod.app.action.STOP_TRACKING"

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, StepCounterService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, StepCounterService::class.java))
        }
    }
}
