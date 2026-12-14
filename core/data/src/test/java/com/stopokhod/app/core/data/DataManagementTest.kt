package com.stopokhod.app.core.data

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.data.diagnostics.CrashReport
import com.stopokhod.app.core.data.diagnostics.CrashReporting
import com.stopokhod.app.core.data.local.FakeStepDayDao
import com.stopokhod.app.core.data.local.StepDayEntity
import com.stopokhod.app.core.data.settings.LegacySettings
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Export and "delete all data" orchestration (docs/AUDIT.md B18, docs/REFACTOR_PLAN.md R5.1). */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
)
class DataManagementTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dao = FakeStepDayDao()
    private val steps = FakeManagementSteps()
    private val settings = FakeManagementSettings()
    private val legacySteps = FakeLegacySteps()
    private val legacySettings = FakeLegacySettings()
    private val crash = FakeCrashReporting()

    private fun management() =
        RoomDataManagement(
            dao = dao,
            steps = steps,
            settings = settings,
            legacySteps = legacySteps,
            legacySettings = legacySettings,
            crashReporting = crash,
            clock = FixedClock(),
            context = context,
            ioDispatcher = Dispatchers.Unconfined,
        )

    @Test
    fun `the suggested file name carries the export date`() {
        assertEquals("stopokhod-history-2024-05-15.csv", management().suggestedExportFileName())
    }

    @Test
    fun `export writes the full history as csv into the selected document`() =
        runTest {
            dao.upsert(StepDayEntity("2024-05-14", 120, 0))
            dao.upsert(StepDayEntity("2024-05-15", 300, 0))
            val target = File(tempFolder.root, "history.csv")

            val result = management().exportHistoryCsv(Uri.fromFile(target).toString())

            assertEquals(2, result.getOrThrow())
            assertEquals(
                csv("date,steps", "2024-05-14,120", "2024-05-15,300"),
                target.readText(),
            )
        }

    @Test
    fun `export of an empty history writes only the header`() =
        runTest {
            val target = File(tempFolder.root, "empty.csv")

            val result = management().exportHistoryCsv(Uri.fromFile(target).toString())

            assertEquals(0, result.getOrThrow())
            assertEquals(csv("date,steps"), target.readText())
        }

    @Test
    fun `an unreadable destination is reported as a failure`() =
        runTest {
            val directory = tempFolder.newFolder("not-a-file")

            val result = management().exportHistoryCsv(Uri.fromFile(directory).toString())

            assertTrue(result.isFailure)
        }

    @Test
    fun `deleteAllData wipes steps settings legacy files and the crash report`() =
        runTest {
            val result = management().deleteAllData()

            assertTrue(result.isSuccess)
            assertEquals(1, steps.deletes)
            assertEquals(1, settings.resets)
            assertTrue(legacySteps.cleared)
            assertTrue(legacySettings.cleared)
            assertEquals(1, crash.calls)
        }

    @Test
    fun `a failed step wipe stops the deletion instead of pretending success`() =
        runTest {
            steps.failDelete = true

            val result = management().deleteAllData()

            assertTrue(result.isFailure)
            assertEquals(0, settings.resets)
            assertFalse(legacySteps.cleared)
            assertEquals(0, crash.calls)
        }

    private fun csv(vararg lines: String): String = lines.joinToString(separator = CRLF, postfix = CRLF)

    private companion object {
        const val CRLF = "\r\n"
    }

    private class FixedClock : Clock {
        override fun today(): LocalDate = LocalDate.of(2024, 5, 15)

        override fun now(): Instant = today().atStartOfDay().toInstant(ZoneOffset.UTC)
    }

    private class FakeManagementSteps : StepRepository {
        override val today: StateFlow<StepDay> = MutableStateFlow(StepDay(LocalDate.of(2024, 5, 15), 0))
        override val history: StateFlow<List<StepDay>> = MutableStateFlow(emptyList())
        var deletes = 0
        var failDelete = false

        override fun initialize() = Unit

        override fun syncDay() = Unit

        override fun onRawCounter(
            raw: Float,
            sensitivity: Sensitivity,
        ): Int = 0

        override fun addSteps(
            delta: Int,
            sensitivity: Sensitivity,
        ): Int = 0

        override fun resetToday() = Unit

        override suspend fun deleteAll(): Result<Unit> {
            deletes++
            return if (failDelete) Result.failure(IOException("disk locked")) else Result.success(Unit)
        }
    }

    private class FakeManagementSettings : SettingsRepository {
        private val flow = MutableStateFlow(UserSettings())
        override val settings: StateFlow<UserSettings> = flow
        override val goal: StateFlow<Goal> = MutableStateFlow(UserSettings().goal)
        override val weight: StateFlow<Weight> = MutableStateFlow(UserSettings().weight)
        override val stepLength: StateFlow<StepLength> = MutableStateFlow(UserSettings().stepLength)
        override val sensitivity: StateFlow<Sensitivity> = MutableStateFlow(UserSettings().sensitivity)
        override val appIcon: StateFlow<AppIcon> = MutableStateFlow(AppIcon.DEFAULT)
        override val trackingPaused: StateFlow<Boolean> = MutableStateFlow(false)
        override val crashReportsOptOut: StateFlow<Boolean> = MutableStateFlow(false)
        override val analyticsOptIn: StateFlow<Boolean> = MutableStateFlow(false)
        var resets = 0

        override suspend fun initialize() = Unit

        override suspend fun current(): UserSettings = flow.value

        override suspend fun setGoal(steps: Int) = Result.success(Unit)

        override suspend fun setWeight(kilograms: Float) = Result.success(Unit)

        override suspend fun setStepLength(centimeters: Float) = Result.success(Unit)

        override suspend fun setSensitivity(points: Int) = Result.success(Unit)

        override suspend fun setTrackingPaused(paused: Boolean) = Result.success(Unit)

        override suspend fun setCrashReportsOptOut(optOut: Boolean) = Result.success(Unit)

        override suspend fun setAnalyticsOptIn(optIn: Boolean) = Result.success(Unit)

        override suspend fun setAppIcon(icon: AppIcon) = Result.success(Unit)

        override suspend fun setAppLanguage(language: com.stopokhod.app.core.model.AppLanguage): Result<Unit> =
            Result.success(Unit)

        override suspend fun resetToDefaults(): Result<Unit> {
            resets++
            flow.value = UserSettings()
            return Result.success(Unit)
        }
    }

    private class FakeLegacySteps : LegacySteps {
        var cleared = false

        override fun snapshot(): LegacySteps.Snapshot? = null

        override fun clear() {
            cleared = true
        }
    }

    private class FakeLegacySettings : LegacySettings {
        var cleared = false

        override fun read(): UserSettings? = null

        override fun clear() {
            cleared = true
        }
    }

    private class FakeCrashReporting : CrashReporting {
        override val lastReport: StateFlow<CrashReport?> = MutableStateFlow(null)
        var calls = 0

        override fun install() = Unit

        override fun clear() {
            calls++
        }
    }
}
