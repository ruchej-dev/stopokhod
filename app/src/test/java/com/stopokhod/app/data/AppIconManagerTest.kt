package com.stopokhod.app.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.data.AppIconManager
import com.stopokhod.app.core.model.AppIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The launcher aliases are the one place where the real `PackageManager` matters: an app update
 * resets component states to the manifest, and the app has to restore exactly one icon
 * (docs/AUDIT.md A11).
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
)
class AppIconManagerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `a fresh install shows only the manifest default`() {
        assertEquals(listOf(AppIcon.DEFAULT), AppIconManager.enabled(context))
    }

    @Test
    fun `switching keeps exactly one alias enabled`() {
        assertTrue(AppIconManager.apply(context, AppIcon.CHIBI).isSuccess)
        assertEquals(listOf(AppIcon.CHIBI), AppIconManager.enabled(context))

        assertTrue(AppIconManager.apply(context, AppIcon.HEAD).isSuccess)
        assertEquals(listOf(AppIcon.HEAD), AppIconManager.enabled(context))
    }

    @Test
    fun `an alias reset to the manifest state counts as enabled`() {
        AppIconManager.apply(context, AppIcon.CHIBI)

        // This is what an app update does: the explicit state of the default alias is dropped.
        context.packageManager.setComponentEnabledSetting(
            component(AppIcon.DEFAULT),
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
            PackageManager.DONT_KILL_APP,
        )

        // Both are visible now, which is exactly the state that has to be repaired.
        assertEquals(listOf(AppIcon.DEFAULT, AppIcon.CHIBI), AppIconManager.enabled(context))
    }

    private fun component(icon: AppIcon): ComponentName =
        ComponentName(context, "${context.packageName}.ui.${icon.alias}")
}
