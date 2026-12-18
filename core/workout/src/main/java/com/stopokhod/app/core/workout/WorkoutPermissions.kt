package com.stopokhod.app.core.workout

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Runtime permission required for the workout health foreground service.
 *
 * Mirrors `TrackingPermissions` without coupling `core:workout` to `core:tracking`: without
 * `ACTIVITY_RECOGNITION` the step sensors deliver no events and API 34+ refuses the health
 * foreground service type.
 */
object WorkoutPermissions {
    fun hasActivityRecognition(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACTIVITY_RECOGNITION,
            ) == PackageManager.PERMISSION_GRANTED

    /**
     * True only when precise location is granted.
     *
     * Route recording and lap measurement need `ACCESS_FINE_LOCATION`: with the approximate
     * (`ACCESS_COARSE_LOCATION`) permission Android never starts the GPS provider, so a request
     * looks registered but delivers no usable fixes. Treat approximate-only as "not granted" so
     * the UI asks the user to allow precise location instead of silently saving empty routes.
     */
    fun hasPreciseLocation(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
}
