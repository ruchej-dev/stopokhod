package com.stopokhod.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.stopokhod.app.data.TrackingPermissions

/** Restarts step tracking after a reboot or an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> {
                if (!TrackingPermissions.hasActivityRecognition(context)) {
                    Log.i(TAG, "Not starting tracking: ACTIVITY_RECOGNITION is not granted")
                    return
                }
                runCatching { StepCounterService.start(context) }
                    .onFailure { Log.w(TAG, "Cannot start the tracking service", it) }
            }
        }
    }

    private companion object {
        const val TAG = "BootReceiver"
    }
}
