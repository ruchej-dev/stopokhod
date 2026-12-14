package com.stopokhod.app.core.tracking

import android.app.Service
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.ServiceCompat
import com.stopokhod.app.core.model.TrackingFailure

/**
 * Enters the foreground with the health type on API 34+.
 *
 * Returns the failure reason after logging in English when the platform rejects the start, or
 * null on success; the caller stops itself in either failure case (docs/AUDIT.md L2).
 */
internal fun Service.startTrackingForeground(
    notification: StepNotification,
    initialSteps: Int,
): TrackingFailure? {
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
        null
    } catch (e: SecurityException) {
        Log.e(TAG, "Missing permission to start a health foreground service", e)
        TrackingFailure.MISSING_PERMISSION
    } catch (e: IllegalStateException) {
        // Android 12+: background starts can be rejected by the system.
        Log.e(TAG, "The system rejected the foreground service start", e)
        TrackingFailure.START_REJECTED
    }
}

private const val TAG = "StepCounterService"
