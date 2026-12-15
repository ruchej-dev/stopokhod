package com.stopokhod.app.core.workout

import android.app.Notification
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
internal fun Service.startWorkoutForeground(
    notification: Notification,
    withLocation: Boolean,
    withHealth: Boolean = true,
): TrackingFailure? {
    val type =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            var flags = 0
            if (withHealth) flags = flags or ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
            if (withLocation) flags = flags or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            flags
        } else {
            0
        }
    return try {
        ServiceCompat.startForeground(this, WorkoutNotification.NOTIFICATION_ID, notification, type)
        null
    } catch (e: SecurityException) {
        Log.e(TAG, "Missing permission to start the workout foreground service", e)
        TrackingFailure.MISSING_PERMISSION
    } catch (e: IllegalStateException) {
        Log.e(TAG, "The system rejected the workout foreground service start", e)
        TrackingFailure.START_REJECTED
    }
}

private const val TAG = "WorkoutService"
