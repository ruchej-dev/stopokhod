package com.stopokhod.app.core.tracking

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Runtime permissions required for step tracking.
 *
 * Sensor availability does not imply permission: `getDefaultSensor` returns a step sensor even
 * when `ACTIVITY_RECOGNITION` is not granted, but no events are delivered (docs/AUDIT.md B2).
 */
object TrackingPermissions {
    fun hasActivityRecognition(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACTIVITY_RECOGNITION,
            ) == PackageManager.PERMISSION_GRANTED

    fun hasNotifications(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

    /**
     * Permissions that exist on this API level and are not granted yet.
     *
     * The version checks also satisfy lint's `InlinedApi`: the constants must not be touched on
     * platforms that do not know them.
     */
    fun missing(context: Context): List<String> =
        buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !hasActivityRecognition(context)) {
                add(Manifest.permission.ACTIVITY_RECOGNITION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifications(context)) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
}
