package com.stopokhod.app.core.data.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Reading and deleting the pre-DataStore settings file (docs/REFACTOR_PLAN.md R2.2, R2.3). */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
)
class SharedPreferencesLegacySettingsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    // One file per test: Robolectric caches SharedPreferences instances for the whole process, so
    // reusing the production file name across tests makes writes disappear.
    private val fileName = "settings-test-${System.nanoTime()}"

    private val legacy = SharedPreferencesLegacySettings(context, fileName)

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
                goal = Goal.of(12_000),
                weight = Weight.of(82f),
                stepLength = StepLength.of(70f),
                sensitivity = Sensitivity.of(70),
                appIcon = AppIcon.BADGE,
            ),
            legacy.read(),
        )
    }

    @Test
    fun `missing keys fall back to the defaults`() {
        write { putInt("goal", 12_000) }

        assertEquals(UserSettings(goal = Goal.of(12_000)), legacy.read())
    }

    @Test
    fun `out of range values from the old version are clamped`() {
        write {
            putInt("goal", 999_999)
            putFloat("weight", -5f)
            putFloat("step_length", 1_000f)
            putInt("sensitivity", 0)
        }

        val settings = legacy.read()

        assertEquals(Goal.Range.endInclusive, settings?.goal?.steps)
        assertEquals(Weight.Range.start, settings?.weight?.kilograms)
        assertEquals(StepLength.Range.endInclusive, settings?.stepLength?.centimeters)
        assertEquals(Sensitivity.Range.first, settings?.sensitivity?.value)
    }

    @Test
    fun `unknown icon names fall back to the default icon`() {
        write { putString("app_icon", "SOMETHING_FROM_THE_FUTURE") }

        assertEquals(AppIcon.DEFAULT, legacy.read()?.appIcon)
    }

    @Test
    fun `clear makes the store empty again`() {
        write { putInt("goal", 12_000) }
        assertEquals(12_000, legacy.read()?.goal?.steps)

        legacy.clear()

        assertNull(legacy.read())
    }

    private fun write(block: SharedPreferences.Editor.() -> Unit) {
        val prefs = context.getSharedPreferences(fileName, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        editor.block()
        editor.commit()
    }
}
