package com.stopokhod.app.core.tracking

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Sensor availability is not permission (docs/AUDIT.md B2). */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
)
class TrackingPermissionsTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val context: Context = application

    @Test
    fun `missing lists both runtime permissions on Android 13 and newer`() {
        shadowOf(application).denyPermissions(
            Manifest.permission.ACTIVITY_RECOGNITION,
            Manifest.permission.POST_NOTIFICATIONS,
        )

        val missing = TrackingPermissions.missing(context)

        assertFalse(TrackingPermissions.hasActivityRecognition(context))
        assertFalse(TrackingPermissions.hasNotifications(context))
        assertEquals(
            listOf(Manifest.permission.ACTIVITY_RECOGNITION, Manifest.permission.POST_NOTIFICATIONS),
            missing,
        )
    }

    @Test
    fun `granted permissions leave nothing missing`() {
        shadowOf(application).grantPermissions(
            Manifest.permission.ACTIVITY_RECOGNITION,
            Manifest.permission.POST_NOTIFICATIONS,
        )

        assertTrue(TrackingPermissions.hasActivityRecognition(context))
        assertTrue(TrackingPermissions.hasNotifications(context))
        assertEquals(emptyList<String>(), TrackingPermissions.missing(context))
    }
}
