package com.stopokhod.app.core.workout

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Precise-vs-approximate location permission for route recording on Android 12+. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = Application::class,
)
class WorkoutPermissionsTest {
    private val application: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun `approximate location alone is not precise enough for route recording`() {
        shadowOf(application).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowOf(application).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)

        assertFalse(WorkoutPermissions.hasPreciseLocation(application))
    }

    @Test
    fun `precise location grants route recording`() {
        shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

        assertTrue(WorkoutPermissions.hasPreciseLocation(application))
    }
}
