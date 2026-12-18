package com.stopokhod.app.core.workout

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.util.Log
import androidx.core.content.ContextCompat

/** One accepted location fix delivered by a [LocationSource]. */
data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    /** Speed reported by the provider in m/s, or null when the provider does not report it. */
    val speedMps: Float?,
)

/**
 * Source of location updates for route recording.
 *
 * An interface so the workout session can be unit-tested with a fake; the production adapter
 * uses the platform [LocationManager] (no Google Play Services dependency).
 */
interface LocationSource {
    /**
     * Starts updates on [looper]; returns false when no location provider is usable or the
     * permission is missing.
     */
    fun start(
        intervalMs: Long,
        minDistanceMeters: Float,
        handler: Handler,
        onLocation: (LocationFix) -> Unit,
    ): Boolean

    fun stop()
}

/** Platform [LocationManager] adapter: GPS and network providers, high accuracy. */
@Suppress("TooGenericExceptionCaught")
internal class AndroidLocationSource(
    context: Context,
) : LocationSource {
    private val appContext = context.applicationContext
    private val manager = appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private var listener: LocationListener? = null
    private var pendingCallback: ((LocationFix) -> Unit)? = null

    @SuppressLint("MissingPermission")
    override fun start(
        intervalMs: Long,
        minDistanceMeters: Float,
        handler: Handler,
        onLocation: (LocationFix) -> Unit,
    ): Boolean {
        if (listener != null) return true
        val hasPreciseLocation =
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        val providers =
            if (hasPreciseLocation) {
                listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                    .filter { provider -> isUsableProvider(provider) }
            } else {
                emptyList()
            }
        if (providers.isEmpty()) {
            val reason =
                if (hasPreciseLocation) {
                    "No enabled location providers; the route will not be recorded"
                } else {
                    "Precise location permission is missing; the route will not be recorded"
                }
            Log.w(TAG, reason)
            return false
        }
        pendingCallback = onLocation
        val newListener =
            object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    pendingCallback?.invoke(
                        LocationFix(
                            latitude = location.latitude,
                            longitude = location.longitude,
                            accuracyMeters = if (location.hasAccuracy()) location.accuracy else Float.MAX_VALUE,
                            speedMps = if (location.hasSpeed()) location.speed else null,
                        ),
                    )
                }
            }
        var startedAny = false
        providers.forEach { provider ->
            try {
                requestOn(provider, intervalMs, minDistanceMeters, newListener, handler)
                startedAny = true
            } catch (e: SecurityException) {
                Log.w(TAG, "Missing location permission for $provider; skipping it", e)
            } catch (e: Exception) {
                Log.w(TAG, "Cannot start location updates for $provider", e)
            }
        }
        return if (startedAny) {
            listener = newListener
            true
        } else {
            pendingCallback = null
            false
        }
    }

    override fun stop() {
        val current = listener ?: return
        listener = null
        pendingCallback = null
        try {
            manager.removeUpdates(current)
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot remove location updates", e)
        }
    }

    private fun isUsableProvider(provider: String): Boolean =
        try {
            manager.allProviders.contains(provider) && manager.isProviderEnabled(provider)
        } catch (e: Exception) {
            Log.w(TAG, "Cannot inspect location provider $provider", e)
            false
        }

    @SuppressLint("MissingPermission")
    private fun requestOn(
        provider: String,
        intervalMs: Long,
        minDistanceMeters: Float,
        listener: LocationListener,
        handler: Handler,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val request =
                android.location.LocationRequest
                    .Builder(intervalMs)
                    .setQuality(android.location.LocationRequest.QUALITY_HIGH_ACCURACY)
                    .setMinUpdateDistanceMeters(minDistanceMeters)
                    .build()
            manager.requestLocationUpdates(provider, request, { runnable -> handler.post(runnable) }, listener)
        } else {
            @Suppress("DEPRECATION")
            manager.requestLocationUpdates(provider, intervalMs, minDistanceMeters, listener, handler.looper)
        }
    }

    private companion object {
        const val TAG = "LocationSource"
    }
}
