package com.stopokhod.app.core.tracking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.stopokhod.app.core.tracking.di.TrackingEntryPoint
import dagger.hilt.EntryPoints
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Restarts step tracking after a reboot or an app update when the user has not paused it. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> {
                val pending = goAsync()
                val entryPoint = EntryPoints.get(context.applicationContext, TrackingEntryPoint::class.java)
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        entryPoint.trackingController().startIfAllowed()
                    } catch (e: IllegalStateException) {
                        Log.w(TAG, "Cannot start tracking after boot", e)
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    private companion object {
        const val TAG = "BootReceiver"
    }
}
