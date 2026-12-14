package com.stopokhod.app.core.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Reader of the pre-Room step storage (docs/AUDIT.md B14, docs/REFACTOR_PLAN.md R2.1). */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
)
class SharedPreferencesLegacyStepsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `an empty legacy store has no snapshot`() {
        assertNull(SharedPreferencesLegacySteps(context).snapshot())
    }

    @Test
    fun `the legacy snapshot carries history today and the raw baseline`() {
        context
            .getSharedPreferences("step_store", Context.MODE_PRIVATE)
            .edit()
            .putString("history", "2024-05-01:100;2024-05-02:250")
            .putString("day", "2024-05-03")
            .putInt("today_steps", 42)
            .putFloat("last_raw", 1_234.5f)
            .commit()

        val snapshot = SharedPreferencesLegacySteps(context).snapshot()

        assertEquals(
            mapOf(LocalDate.of(2024, 5, 1) to 100, LocalDate.of(2024, 5, 2) to 250),
            snapshot?.history,
        )
        assertEquals(LocalDate.of(2024, 5, 3), snapshot?.today)
        assertEquals(42, snapshot?.todaySteps)
        assertEquals(1_234.5f, snapshot?.lastRaw)
    }

    @Test
    fun `clear deletes the legacy preferences file`() {
        context
            .getSharedPreferences("step_store", Context.MODE_PRIVATE)
            .edit()
            .putInt("today_steps", 42)
            .commit()
        val legacy = SharedPreferencesLegacySteps(context)

        legacy.clear()

        assertNull(legacy.snapshot())
    }

    @Test
    fun `an invalid stored day is ignored and negative counts are clamped`() {
        context
            .getSharedPreferences("step_store", Context.MODE_PRIVATE)
            .edit()
            .putString("history", "2024-05-01:100")
            .putString("day", "03.05.2024")
            .putInt("today_steps", -10)
            .putFloat("last_raw", -1f)
            .commit()

        val snapshot = SharedPreferencesLegacySteps(context).snapshot()

        assertNull(snapshot?.today)
        assertEquals(0, snapshot?.todaySteps ?: -1)
        assertNull(snapshot?.lastRaw)
    }
}
