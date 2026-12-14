package com.stopokhod.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** После перезагрузки/обновления приложения счётчик продолжает работать. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> {
                runCatching { StepCounterService.start(context) }
            }
        }
    }
}
