package com.stopokhod.app.core.tracking

import android.app.Service
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.ServiceCompat

/**
 * Enters the foreground with the health type on API 34+ (older versions do not know the type and
 * still require the permission for the health foreground service).
 *
 * Returns false after logging when the platform rejects the start; the caller then stops itself.
 */
internal fun Service.startTrackingForeground(
    notification: StepNotification,
    initialSteps: Int,
): Boolean {
    val type =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
        } else {
            0
        }
    return try {
        ServiceCompat.startForeground(
            this,
            StepNotification.NOTIFICATION_ID,
            notification.build(initialSteps),
            type,
        )
        true
    } catch (e: SecurityException) {
        Log.e(TAG, "Missing permission to start a health foreground service", e)
        false
    } catch (e: IllegalStateException) {
        // Android 12+: background starts can be rejected by the system.
        Log.e(TAG, "The system rejected the foreground service start", e)
        false
    }
}

private const val TAG = "StepCounterService"
