package com.stopokhod.app.data.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.data.AppIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Reading and deleting the pre-DataStore settings file (docs/REFACTOR_PLAN.md R2.2). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SharedPreferencesLegacySettingsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val legacy = SharedPreferencesLegacySettings(context)

    @Before
    fun setUp() {
        legacy.clear()
    }

    @Test
    fun `an untouched file is reported as empty`() {
        assertNull(legacy.read())
    }

    @Test
    fun `all stored values are mapped to the domain type`() {
        write {
            putInt("goal", 12_000)
            putFloat("weight", 82f)
            putFloat("step_length", 70f)
            putInt("sensitivity", 70)
            putString("app_icon", AppIcon.BADGE.name)
        }

        assertEquals(
            UserSettings(
                goal = 12_000,
                weightKg = 82f,
                stepLengthCm = 70f,
                sensitivity = 70,
                appIcon = AppIcon.BADGE,
            ),
            legacy.read(),
        )
    }

    @Test
    fun `missing keys fall back to the defaults`() {
        write { putInt("goal", 12_000) }

        assertEquals(UserSettings(goal = 12_000), legacy.read())
    }

    @Test
    fun `unknown icon names fall back to the default icon`() {
        write { putString("app_icon", "SOMETHING_FROM_THE_FUTURE") }

        assertEquals(AppIcon.DEFAULT, legacy.read()?.appIcon)
    }

    @Test
    fun `clear makes the store empty again`() {
        write { putInt("goal", 12_000) }
        assertEquals(12_000, legacy.read()?.goal)

        legacy.clear()

        assertNull(legacy.read())
    }

    /**
     * Writes the legacy file the way the old app version did.
     *
     * `SharedPreferences` loads its file on a background thread; an edit issued before that load
     * finishes is dropped. Reading `all` first waits for the load, exactly like a real reader.
     */
    private fun write(block: SharedPreferences.Editor.() -> Unit) {
        val prefs = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
        prefs.all
        val editor = prefs.edit()
        editor.block()
        editor.commit()
    }

    private companion object {
        const val FILE_NAME = "settings"
    }
}
