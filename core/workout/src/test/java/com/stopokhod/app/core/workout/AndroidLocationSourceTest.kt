package com.stopokhod.app.core.workout

import android.Manifest
import android.app.Application
import android.os.Handler
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Route recording must refuse to look active when only approximate location is granted. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = Application::class,
)
class AndroidLocationSourceTest {
    private val application: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun `approximate location only does not start route updates`() {
        shadowOf(application).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        shadowOf(application).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        val source = AndroidLocationSource(application)

        val started =
            source.start(
                intervalMs = 5_000L,
                minDistanceMeters = 10f,
                handler = Handler(Looper.getMainLooper()),
                onLocation = {},
            )

        assertFalse(started)
    }
}
