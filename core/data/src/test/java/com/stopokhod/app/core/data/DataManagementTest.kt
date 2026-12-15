package com.stopokhod.app.core.data

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.data.debug.StepDebugRepository
import com.stopokhod.app.core.data.diagnostics.CrashReport
import com.stopokhod.app.core.data.diagnostics.CrashReporting
import com.stopokhod.app.core.data.local.FakeStepDayDao
import com.stopokhod.app.core.data.local.StepDayEntity
import com.stopokhod.app.core.data.settings.LegacySettings
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.RoutePoint
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepDebugEvent
import com.stopokhod.app.core.model.StepDebugState
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import com.stopokhod.app.core.model.WorkoutSession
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
    private val workouts = FakeManagementWorkouts()
    private val mapTiles = FakeMapTiles()
    private val settings = FakeManagementSettings()
    private val legacySteps = FakeLegacySteps()
    private val legacySettings = FakeLegacySettings()
    private val crash = FakeCrashReporting()
    private val debug = FakeManagementDebug()

    private fun management() =
        RoomDataManagement(
            dao = dao,
            steps = steps,
            workouts = workouts,
            mapTiles = mapTiles,
            settings = settings,
            legacySteps = legacySteps,
            legacySettings = legacySettings,
            crashReporting = crash,
            debug = debug,
            clock = FixedClock(),
            context = context,
            ioDispatcher = Dispatchers.Unconfined,
        )

    @Test
    fun `a csv export can be read back for import`() =
        runTest {
            val file = File(tempFolder.root, "history.csv")
            file.writeText(
                """
                date,steps
                2024-05-13,1500
                2024-05-14,2500
                """.trimIndent() + "\n",
            )

            val result = management().readHistoryCsv(Uri.fromFile(file).toString())

            assertEquals(
                listOf(
                    StepDay(LocalDate.of(2024, 5, 13), 1_500),
                    StepDay(LocalDate.of(2024, 5, 14), 2_500),
                ),
                result.getOrThrow(),
            )
        }

    @Test
    fun `a broken csv is rejected without touching the history`() =
        runTest {
            val file = File(tempFolder.root, "broken.csv")
            file.writeText(
                """
                date,steps
                not-a-date,10
                """.trimIndent(),
            )

            val result = management().readHistoryCsv(Uri.fromFile(file).toString())

            assertTrue(result.isFailure)
            assertTrue(dao.stored().isEmpty())
        }

    @Test
    fun `a csv with future dates is rejected`() =
        runTest {
            val file = File(tempFolder.root, "future.csv")
            file.writeText(
                """
                date,steps
                2024-05-16,1000
                """.trimIndent(),
            )

            val result = management().readHistoryCsv(Uri.fromFile(file).toString())

            assertTrue(result.isFailure)
        }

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
    fun `exportRouteGpx writes a named gpx track`() =
        runTest {
            val target = File(tempFolder.root, "route.gpx")
            val route =
                listOf(
                    RoutePoint(55.7558, 37.6173, 0L),
                    RoutePoint(55.7565, 37.6185, 5_000L),
                )

            val result =
                management().exportRouteGpx(
                    documentUri = Uri.fromFile(target).toString(),
                    name = "Morning loop",
                    route = route,
                    startedAtEpochMs = 1_700_000_000_000L,
                )

            assertTrue(result.isSuccess)
            val gpx = target.readText()
            assertTrue(gpx.contains("<name>Morning loop</name>"))
            assertTrue(gpx.contains("""<trkpt lat="55.7558" lon="37.6173">"""))
        }

    @Test
    fun `deleteAllData wipes steps workouts settings legacy files and the crash report`() =
        runTest {
            val result = management().deleteAllData()

            assertTrue(result.isSuccess)
            assertEquals(1, steps.deletes)
            assertEquals(1, workouts.deletes)
            assertEquals(1, mapTiles.clears)
            assertEquals(1, settings.resets)
            assertTrue(legacySteps.cleared)
            assertTrue(legacySettings.cleared)
            assertEquals(1, crash.calls)
            assertEquals(1, debug.clears)
        }

    @Test
    fun `a failed step wipe stops the deletion instead of pretending success`() =
        runTest {
            steps.failDelete = true

            val result = management().deleteAllData()

            assertTrue(result.isFailure)
            assertEquals(0, workouts.deletes)
            assertEquals(0, settings.resets)
            assertFalse(legacySteps.cleared)
            assertEquals(0, crash.calls)
        }

    @Test
    fun `a failed workout wipe stops the deletion instead of pretending success`() =
        runTest {
            workouts.failDelete = true

            val result = management().deleteAllData()

            assertTrue(result.isFailure)
            assertEquals(1, steps.deletes)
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

        override fun setTodaySteps(steps: Int) = Unit

        override suspend fun setDaySteps(
            date: LocalDate,
            steps: Int,
        ): Result<Unit> = Result.success(Unit)

        override suspend fun importDays(days: List<StepDay>): Result<Int> = Result.success(days.size)

        override suspend fun deleteAll(): Result<Unit> {
            deletes++
            return if (failDelete) Result.failure(IOException("disk locked")) else Result.success(Unit)
        }
    }

    private class FakeManagementWorkouts : WorkoutRepository {
        override val sessions: StateFlow<List<WorkoutSession>> = MutableStateFlow(emptyList())
        var deletes = 0
        var failDelete = false

        override suspend fun save(session: WorkoutSession): Result<Long> = Result.success(1L)

        override suspend fun delete(id: Long): Result<Unit> = Result.success(Unit)

        override suspend fun deleteAll(): Result<Unit> {
            deletes++
            return if (failDelete) Result.failure(IOException("disk locked")) else Result.success(Unit)
        }
    }

    private class FakeMapTiles : MapTileRepository {
        var clears = 0

        override suspend fun tile(
            provider: com.stopokhod.app.core.model.MapProvider,
            zoom: Int,
            x: Int,
            y: Int,
        ): Result<ByteArray> = Result.success(ByteArray(0))

        override suspend fun clearCache() {
            clears++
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
        override val showEmptyDays: StateFlow<Boolean> = MutableStateFlow(false)
        override val healthConnectEnabled: StateFlow<Boolean> = MutableStateFlow(false)
        override val mapProvider: StateFlow<com.stopokhod.app.core.model.MapProvider> =
            MutableStateFlow(com.stopokhod.app.core.model.MapProvider.OPEN_STREET_MAP)
        override val routeDetail: StateFlow<com.stopokhod.app.core.model.RouteDetail> =
            MutableStateFlow(com.stopokhod.app.core.model.RouteDetail.NORMAL)
        var resets = 0

        override val cartoApiKey: StateFlow<String> = MutableStateFlow("")
        override val googleApiKey: StateFlow<String> = MutableStateFlow("")

        override suspend fun initialize() = Unit

        override suspend fun current(): UserSettings = flow.value

        override suspend fun setGoal(steps: Int) = Result.success(Unit)

        override suspend fun setWeight(kilograms: Float) = Result.success(Unit)

        override suspend fun setStepLength(centimeters: Float) = Result.success(Unit)

        override suspend fun setSensitivity(points: Int) = Result.success(Unit)

        override suspend fun setTrackingPaused(paused: Boolean) = Result.success(Unit)

        override suspend fun setCrashReportsOptOut(optOut: Boolean) = Result.success(Unit)

        override suspend fun setAnalyticsOptIn(optIn: Boolean) = Result.success(Unit)

        override suspend fun setMapProvider(provider: com.stopokhod.app.core.model.MapProvider): Result<Unit> =
            Result.success(Unit)

        override suspend fun setRouteDetail(detail: com.stopokhod.app.core.model.RouteDetail): Result<Unit> =
            Result.success(Unit)

        override suspend fun setAppIcon(icon: AppIcon) = Result.success(Unit)

        override suspend fun setAppLanguage(language: com.stopokhod.app.core.model.AppLanguage): Result<Unit> =
            Result.success(Unit)

        override suspend fun setCartoApiKey(key: String): Result<Unit> = Result.success(Unit)

        override suspend fun setGoogleApiKey(key: String): Result<Unit> = Result.success(Unit)

        override suspend fun setHealthConnectEnabled(enabled: Boolean): Result<Unit> = Result.success(Unit)

        override suspend fun setShowEmptyDays(show: Boolean): Result<Unit> = Result.success(Unit)

        override suspend fun setOnboardingCompleted(completed: Boolean): Result<Unit> = Result.success(Unit)

        override suspend fun resetToDefaults(): Result<Unit> {
            resets++
            flow.value = UserSettings()
            return Result.success(Unit)
        }
    }

    private class FakeManagementDebug : StepDebugRepository {
        override val state: StateFlow<StepDebugState> = MutableStateFlow(StepDebugState())
        var clears = 0

        override fun initialize() = Unit

        override fun recordRawCounter(
            raw: Float,
            todaySteps: Int,
        ) = Unit

        override fun recordStepDelta(
            delta: Int,
            todaySteps: Int,
        ) = Unit

        override fun recordMotion(deviationMps2: Float) = Unit

        override suspend fun setEnabled(enabled: Boolean): Result<Unit> = Result.success(Unit)

        override suspend fun clear(): Result<Unit> {
            clears++
            return Result.success(Unit)
        }

        override suspend fun recentEvents(limit: Int): List<StepDebugEvent> = emptyList()

        override fun suggestedExportFileName(): String = "debug.csv"

        override suspend fun exportCsv(documentUri: String): Result<Int> = Result.success(0)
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
