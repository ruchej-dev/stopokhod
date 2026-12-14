package com.stopokhod.app.core.tracking

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import java.text.NumberFormat

/**
 * Owns the foreground notification: channel, builder and the immutable parts of the intent.
 *
 * The builder is created once; updates only change the text and call `notify`, so ticks do not
 * rebuild the `PendingIntent` or the channel (docs/AUDIT.md O9).
 */
internal class StepNotification(
    private val context: Context,
) {
    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    // Launch through the launcher intent so the module does not depend on the app's Activity.
    private val openApp: PendingIntent? by lazy {
        context.packageManager
            .getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            ?.putExtra(TrackingIntents.EXTRA_OPEN_TODAY, true)
            ?.let { intent ->
                PendingIntent.getActivity(
                    context,
                    0,
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            }
    }

    private val builder: NotificationCompat.Builder by lazy {
        NotificationCompat
            .Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_steps)
            .setContentTitle(context.getString(R.string.notification_title))
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(
                R.drawable.ic_stat_stop,
                context.getString(R.string.notification_action_stop),
                stopTrackingIntent(),
            )
            .also { builder -> openApp?.let(builder::setContentIntent) }
    }

    private fun stopTrackingIntent(): PendingIntent =
        PendingIntent.getService(
            context,
            1,
            Intent(context, StepCounterService::class.java)
                .setAction(StepCounterService.ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun createChannel() {
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.notification_channel_description)
                setShowBadge(false)
            }
        manager.createNotificationChannel(channel)
    }

    fun build(steps: Int): Notification = builder.setContentText(stepsText(steps)).build()

    fun notify(steps: Int) {
        manager.notify(NOTIFICATION_ID, build(steps))
    }

    private fun stepsText(steps: Int): CharSequence =
        context.resources.getQuantityString(
            R.plurals.steps_count_today,
            steps,
            NumberFormat.getIntegerInstance(context.resources.configuration.locales[0]).format(steps),
        )

    companion object {
        const val NOTIFICATION_ID = 1001
        const val CHANNEL_ID = "step_counter"
    }
}
