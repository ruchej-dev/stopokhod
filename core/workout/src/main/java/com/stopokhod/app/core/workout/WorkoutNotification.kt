package com.stopokhod.app.core.workout

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.stopokhod.app.core.model.LapMeasureState
import com.stopokhod.app.core.model.WorkoutState
import java.text.NumberFormat
import java.util.Locale

/**
 * Foreground notification of an active workout or calibration run.
 *
 * Updated at most once per second; the channel, PendingIntents and builder are created once so a
 * tick only changes the text (docs/AUDIT.md O9).
 */
internal class WorkoutNotification(
    private val context: Context,
) {
    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    // Launch through the launcher intent; the app reads EXTRA_OPEN_WORKOUT and opens the tab.
    private val openApp: PendingIntent? by lazy {
        context.packageManager
            .getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            ?.putExtra(WorkoutIntents.EXTRA_OPEN_WORKOUT, true)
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
            .setSmallIcon(R.drawable.ic_workout_run)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(
                R.drawable.ic_stat_finish,
                context.getString(R.string.workout_notification_action_finish),
                finishIntent(),
            ).also { notificationBuilder -> openApp?.let(notificationBuilder::setContentIntent) }
    }

    fun createChannel() {
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.workout_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.workout_notification_channel_description)
                setShowBadge(false)
            }
        manager.createNotificationChannel(channel)
    }

    fun buildWorkout(state: WorkoutState.Active?): Notification {
        val title = context.getString(R.string.workout_notification_title)
        if (state == null) return builder.setContentTitle(title).build()
        val stepsText = stepsText(state.steps)
        val text =
            if (state.paused) {
                context.getString(R.string.workout_notification_paused)
            } else {
                val locale = context.resources.configuration.locales[0]
                val km = String.format(locale, "%.2f", state.distanceMeters / METERS_PER_KM)
                context.getString(
                    R.string.workout_notification_text,
                    formatElapsed(state.elapsedMs),
                    stepsText,
                    km,
                )
            }
        return builder.setContentTitle(title).setContentText(text).build()
    }

    fun notifyWorkout(state: WorkoutState.Active) {
        manager.notify(NOTIFICATION_ID, buildWorkout(state))
    }

    fun buildLapMeasure(state: LapMeasureState.Active?): Notification {
        val title = context.getString(R.string.workout_notification_measure_title)
        if (state == null) return builder.setContentTitle(title).build()
        val text =
            if (state.paused) {
                context.getString(R.string.workout_notification_paused)
            } else {
                val locale = context.resources.configuration.locales[0]
                val meters = String.format(locale, "%.0f", state.distanceMeters)
                context.getString(
                    R.string.workout_notification_measure_text,
                    formatElapsed(state.elapsedMs),
                    meters,
                )
            }
        return builder.setContentTitle(title).setContentText(text).build()
    }

    fun notifyLapMeasure(state: LapMeasureState.Active) {
        manager.notify(NOTIFICATION_ID, buildLapMeasure(state))
    }

    fun buildCalibration(steps: Int): Notification =
        builder
            .setContentTitle(context.getString(R.string.workout_notification_calibration_title))
            .setContentText(stepsText(steps))
            .build()

    fun notifyCalibration(steps: Int) {
        manager.notify(NOTIFICATION_ID, buildCalibration(steps))
    }

    private fun finishIntent(): PendingIntent =
        PendingIntent.getService(
            context,
            2,
            Intent(context, WorkoutService::class.java).setAction(WorkoutIntents.ACTION_FINISH),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun stepsText(steps: Int): String {
        val locale = context.resources.configuration.locales[0]
        val count = NumberFormat.getIntegerInstance(locale).format(steps)
        return context.resources.getQuantityString(R.plurals.workout_notification_steps, steps, count)
    }

    private fun formatElapsed(elapsedMs: Long): String {
        val totalSeconds = (elapsedMs / 1000).coerceAtLeast(0)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    companion object {
        const val NOTIFICATION_ID = 1002
        const val CHANNEL_ID = "workout_active"
        private const val METERS_PER_KM = 1000f
    }
}
