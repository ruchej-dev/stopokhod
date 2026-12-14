package com.stopokhod.app.core.tracking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.stopokhod.app.core.tracking.di.TrackingEntryPoint
import dagger.hilt.EntryPoints

/**
 * Closes the previous day when the device date, time or time zone changes while the process is
 * alive. Without this, the previous day would only be recorded on the next sensor event.
 */
class DayChangeReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        when (intent.action) {
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> {
                val entryPoint = EntryPoints.get(context.applicationContext, TrackingEntryPoint::class.java)
                entryPoint.stepRepository().syncDay()
            }
        }
    }
}
