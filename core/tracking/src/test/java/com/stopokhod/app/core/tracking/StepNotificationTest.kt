package com.stopokhod.app.core.tracking

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Foreground notification copy, channel and update path (docs/REFACTOR_PLAN.md R3.4). */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
)
class StepNotificationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `create channel registers a low importance channel with localized copy`() {
        val notification = StepNotification(context)

        notification.createChannel()

        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = manager.getNotificationChannel(StepNotification.CHANNEL_ID)
        assertNotNull(channel)
        assertEquals(NotificationManager.IMPORTANCE_LOW, channel.importance)
        assertEquals(context.getString(R.string.notification_channel_name), channel.name.toString())
    }

    @Test
    fun `the notification carries the current step count and a stop action`() {
        val notification = StepNotification(context).build(1_234)

        assertEquals(
            context.getString(R.string.notification_title),
            notification.extras.getString(Notification.EXTRA_TITLE),
        )
        assertEquals("1,234 steps today", notification.extras.getString(Notification.EXTRA_TEXT))
        assertEquals(R.drawable.ic_stat_head, notification.smallIcon?.resId)
        assertEquals(1, notification.actions.size)
        assertEquals(
            context.getString(R.string.notification_action_stop),
            notification.actions
                .single()
                .title
                .toString(),
        )
    }

    @Test
    fun `notify posts the notification with the fixed id`() {
        val notification = StepNotification(context)
        notification.createChannel()

        notification.notify(42)

        val manager = context.getSystemService(Application.NOTIFICATION_SERVICE) as NotificationManager
        val posted = manager.activeNotifications.single()
        assertEquals(StepNotification.NOTIFICATION_ID, posted.id)
        assertEquals("42 steps today", posted.notification.extras.getString(Notification.EXTRA_TEXT))
    }
}
