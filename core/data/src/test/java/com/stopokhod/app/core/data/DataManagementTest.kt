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
import com.stopokhod.app.core.model.CleanupResult
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.DataProtocolCodec
import com.stopokhod.app.core.model.DateRange
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.RoutePoint
import com.stopokhod.app.core.model.RouteStop
import com.stopokhod.app.core.model.RouteTransport
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepDebugEvent
import com.stopokhod.app.core.model.StepDebugState
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.StorageSpec
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import com.stopokhod.app.core.model.WorkoutSample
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
    fun `exportRouteGpx writes stop waypoints when stops are present`() =
        runTest {
            val target = File(tempFolder.root, "route-stops.gpx")
            val route =
                listOf(
                    RoutePoint(55.7558, 37.6173, 0L),
                    RoutePoint(55.7565, 37.6185, 5_000L),
                )
            val stops =
                listOf(
                    RouteStop(
                        startElapsedMs = 1_000L,
                        endElapsedMs = 241_000L,
                        durationMs = 240_000L,
                        steps = 300,
                        distanceMeters = 200f,
                        latitude = 55.756,
                        longitude = 37.618,
                        radiusMeters = 50f,
                    ),
                )

            val result =
                management().exportRouteGpx(
                    documentUri = Uri.fromFile(target).toString(),
                    name = "Shop loop",
                    route = route,
                    startedAtEpochMs = 1_700_000_000_000L,
                    stops = stops,
                )

            assertTrue(result.isSuccess)
            val gpx = target.readText()
            assertTrue(gpx.contains("""<wpt lat="55.756" lon="37.618">"""))
            assertTrue(gpx.contains("<desc>Stop 4 min</desc>"))
        }

    @Test
    @Suppress("LongMethod")
    fun `json export includes stops transport and motion aggregates`() =
        runTest {
            workouts.sessionsFlow.value =
                listOf(
                    sessionAt(7L, "2024-05-15T10:00:00Z").copy(
                        route =
                            listOf(
                                RoutePoint(55.0, 37.0, 0L, 3f, motionConfirmed = true, motionConfidence = 0.9f),
                                RoutePoint(55.001, 37.0, 5_000L, 3f, motionConfirmed = false, motionConfidence = 0.6f),
                            ),
                        samples =
                            listOf(
                                WorkoutSample(
                                    elapsedMs = 5_000L,
                                    distanceMeters = 5f,
                                    speedKmh = 4f,
                                    steps = 10,
                                    motionMps2 = 1.2f,
                                    peakMotionMps2 = 2.5f,
                                    motionPeakCount = 4,
                                    lateralPeakMps2 = 0.7f,
                                    motionSampleCount = 50,
                                ),
                            ),
                        stops =
                            listOf(
                                RouteStop(
                                    startElapsedMs = 1_000L,
                                    endElapsedMs = 181_000L,
                                    durationMs = 180_000L,
                                    steps = 100,
                                    distanceMeters = 50f,
                                    latitude = 55.0,
                                    longitude = 37.0,
                                    radiusMeters = 50f,
                                ),
                            ),
                        routeTransport = RouteTransport.BIKE,
                        routeTransportConfidence = 0.8f,
                        motionValidated = true,
                        motionConfirmedDistanceMeters = 20f,
                        motionUnconfirmedDistanceMeters = 3f,
                        motionGapConfirmedMs = 15_000L,
                        motionGapUnconfirmedMs = 2_000L,
                    ),
                )
            val target = File(tempFolder.root, "export-motion.json")

            management().exportDataJson(Uri.fromFile(target).toString()).getOrThrow()
            val workout =
                DataProtocolCodec
                    .decode(target.readText())
                    .getOrThrow()
                    .workouts
                    ?.single()

            assertEquals("BIKE", workout?.routeTransport)
            assertEquals(0.8f, workout?.routeTransportConfidence ?: 0f, 0.001f)
            assertEquals(1, workout?.stops?.size)
            assertEquals(180_000L, workout?.stops?.single()?.durationMs)
            assertEquals(true, workout?.motion?.validated)
            assertEquals(20f, workout?.motion?.confirmedDistanceMeters ?: 0f, 0.001f)
            assertEquals(2.5f, workout?.motion?.peakMps2 ?: 0f, 0.001f)
            assertEquals(4, workout?.motion?.peakCount)
            assertEquals(true, workout?.route?.first()?.motionConfirmed)
            assertEquals(false, workout?.route?.last()?.motionConfirmed)
            assertEquals(50, workout?.samples?.single()?.motionSampleCount)
        }

    @Test
    fun `json import carries stops transport and motion validation`() =
        runTest {
            workouts.sessionsFlow.value =
                listOf(
                    sessionAt(7L, "2024-05-15T10:00:00Z").copy(
                        route = listOf(RoutePoint(55.0, 37.0, 0L), RoutePoint(55.001, 37.0, 5_000L)),
                        stops =
                            listOf(
                                RouteStop(
                                    startElapsedMs = 0L,
                                    endElapsedMs = 180_000L,
                                    durationMs = 180_000L,
                                    steps = 50,
                                    distanceMeters = 30f,
                                    latitude = 55.0,
                                    longitude = 37.0,
                                    radiusMeters = 50f,
                                ),
                            ),
                        routeTransport = RouteTransport.CAR,
                        routeTransportConfidence = 0.9f,
                        motionValidated = true,
                        motionConfirmedDistanceMeters = 10f,
                        motionUnconfirmedDistanceMeters = 1f,
                    ),
                )
            val target = File(tempFolder.root, "export-import-motion.json")
            management().exportDataJson(Uri.fromFile(target).toString()).getOrThrow()

            val plan = management().readDataJson(Uri.fromFile(target).toString()).getOrThrow()
            val imported = plan.workouts.single()

            assertEquals(RouteTransport.CAR, imported.routeTransport)
            assertEquals(1, imported.stops.size)
            assertEquals(180_000L, imported.stops.single().durationMs)
            assertTrue(imported.motionValidated)
            assertEquals(10f, imported.motionConfirmedDistanceMeters, 0.001f)
            assertEquals(1f, imported.motionUnconfirmedDistanceMeters, 0.001f)
        }

    @Test
    fun `exportDataJson writes the protocol bundle with steps workouts and corrected routes`() =
        runTest {
            dao.upsert(StepDayEntity("2024-05-15", 300, 0))
            workouts.sessionsFlow.value =
                listOf(
                    WorkoutSession(
                        id = 7L,
                        startedAtEpochMs = 1_700_000_000_000L,
                        endedAtEpochMs = 1_700_000_060_000L,
                        activeDurationMs = 60_000L,
                        steps = 100,
                        distanceMeters = 120f,
                        averageSpeedKmh = 6f,
                        maxSpeedKmh = 900f,
                        stepLengthCm = 71f,
                        source = null,
                        usesGpsDistance = true,
                        route =
                            listOf(
                                RoutePoint(50.6610, 36.1830, 0L, 3f),
                                RoutePoint(50.6614, 36.1830, 30_000L, 3f),
                                RoutePoint(50.6620, 36.1840, 32_000L, 60f),
                                RoutePoint(50.6618, 36.1830, 60_000L, 3f),
                            ),
                    ),
                )
            val target = File(tempFolder.root, "export.json")

            val result = management().exportDataJson(Uri.fromFile(target).toString())

            val summary = result.getOrThrow()
            assertEquals(1, summary.days)
            assertEquals(1, summary.workouts)
            val decoded = DataProtocolCodec.decode(target.readText()).getOrThrow()
            assertEquals("stopokhod.data", decoded.protocol)
            assertEquals(1, decoded.steps?.size)
            val route =
                decoded.workouts
                    ?.single()
                    ?.route
                    .orEmpty()
            assertEquals(4, route.size)
            assertEquals(
                1,
                decoded.workouts
                    ?.single()
                    ?.routeCorrection
                    ?.rejectedAccuracy,
            )
            assertTrue(
                decoded.workouts
                    ?.single()
                    ?.correctedRoute
                    .orEmpty()
                    .isNotEmpty(),
            )
        }

    @Test
    fun `exportRouteKml writes a line string for the route`() =
        runTest {
            val target = File(tempFolder.root, "route.kml")
            val route =
                listOf(
                    RoutePoint(50.6510, 36.1810, 0L),
                    RoutePoint(50.6513, 36.1814, 30_000L),
                )

            val result =
                management().exportRouteKml(
                    documentUri = Uri.fromFile(target).toString(),
                    name = "Stadium loop",
                    route = route,
                    startedAtEpochMs = 1_700_000_000_000L,
                )

            assertTrue(result.isSuccess)
            val kml = target.readText()
            assertTrue(kml.contains("<name>Stadium loop</name>"))
            assertTrue(kml.contains("<LineString>"))
            assertTrue(kml.contains("36.1810000,50.6510000,0 36.1814000,50.6513000,0"))
        }

    @Test
    fun `exportAllRoutesGpx writes a multi-track file and skips empty routes`() =
        runTest {
            workouts.sessionsFlow.value =
                listOf(
                    WorkoutSession(
                        id = 1L,
                        startedAtEpochMs = 1_700_000_000_000L,
                        endedAtEpochMs = 1_700_000_060_000L,
                        activeDurationMs = 60_000L,
                        steps = 10,
                        distanceMeters = 10f,
                        averageSpeedKmh = 3f,
                        maxSpeedKmh = 4f,
                        stepLengthCm = 71f,
                        source = null,
                        route =
                            listOf(
                                RoutePoint(50.6610, 36.1830, 0L, 3f),
                                RoutePoint(50.6613, 36.1830, 30_000L, 3f),
                            ),
                    ),
                    WorkoutSession(
                        id = 2L,
                        startedAtEpochMs = 2L,
                        endedAtEpochMs = 3L,
                        activeDurationMs = 1L,
                        steps = 1,
                        distanceMeters = 1f,
                        averageSpeedKmh = 1f,
                        maxSpeedKmh = 1f,
                        stepLengthCm = 71f,
                        source = null,
                        route = emptyList(),
                    ),
                )
            val target = File(tempFolder.root, "routes.gpx")

            val count = management().exportAllRoutesGpx(Uri.fromFile(target).toString()).getOrThrow()

            assertEquals(1, count)
            val gpx = target.readText()
            assertTrue(gpx.contains("<name>Stopokhod 1</name>"))
            assertEquals(1, Regex("<trk>").findAll(gpx).count())
        }

    @Test
    fun `storage summary reports counts oldest dates and archive suggestion`() =
        runTest {
            dao.upsert(StepDayEntity("2024-01-01", 100, 0))
            dao.upsert(StepDayEntity("2024-05-15", 200, 0))
            workouts.sessionsFlow.value =
                listOf(
                    sessionAt(1L, "2019-05-01T10:00:00Z"),
                    sessionAt(2L, "2024-05-10T10:00:00Z"),
                )

            val summary = management().storageSummary().getOrThrow()

            assertEquals(2, summary.workoutCount)
            assertEquals(2, summary.stepDayCount)
            assertEquals(LocalDate.of(2019, 5, 1), summary.oldestWorkout)
            assertEquals(LocalDate.of(2024, 1, 1), summary.oldestStep)
            assertTrue(summary.shouldSuggestArchive)
        }

    @Test
    fun `cleanup preview counts workouts and step days in the range`() =
        runTest {
            dao.upsert(StepDayEntity("2024-05-14", 100, 0))
            dao.upsert(StepDayEntity("2024-05-15", 200, 0))
            workouts.sessionsFlow.value =
                listOf(
                    sessionAt(1L, "2024-05-14T10:00:00Z"),
                    sessionAt(2L, "2024-05-15T10:00:00Z"),
                )

            val preview =
                management()
                    .cleanupPreview(DateRange(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 5, 14)))
                    .getOrThrow()

            assertEquals(1, preview.workoutCount)
            assertEquals(1, preview.stepDayCount)
            assertTrue(preview.hasData)
        }

    @Test
    fun `deleteRange removes steps and workouts in the range and keeps the rest`() =
        runTest {
            dao.upsert(StepDayEntity("2024-05-14", 100, 0))
            dao.upsert(StepDayEntity("2024-05-15", 200, 0))
            workouts.sessionsFlow.value =
                listOf(
                    sessionAt(1L, "2024-05-14T10:00:00Z"),
                    sessionAt(2L, "2024-05-15T10:00:00Z"),
                )

            val result =
                management()
                    .deleteRange(DateRange(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 5, 14)))
                    .getOrThrow()

            assertEquals(CleanupResult(deletedWorkouts = 1, deletedStepDays = 1), result)
            assertEquals(listOf("2024-05-15"), dao.stored().keys.toList())
            assertEquals(listOf(2L), workouts.sessionsFlow.value.map { it.id })
        }

    @Test
    fun `protocol export includes the workout name and distance unit`() =
        runTest {
            workouts.sessionsFlow.value = listOf(sessionAt(7L, "2024-05-15T10:00:00Z").copy(name = "Evening run"))
            settings.update { it.copy(distanceUnit = com.stopokhod.app.core.model.DistanceUnit.METERS) }

            val bundle = management().buildDataBundle().getOrThrow()

            assertEquals("Evening run", bundle.workouts?.single()?.name)
            assertEquals("METERS", bundle.settings?.distanceUnit)
        }

    @Test
    fun `selection limits export by date range and can omit routes`() =
        runTest {
            dao.upsert(StepDayEntity("2024-05-14", 100, 0))
            dao.upsert(StepDayEntity("2024-05-15", 200, 0))
            workouts.sessionsFlow.value =
                listOf(
                    sessionAt(1L, "2024-05-14T10:00:00Z").copy(
                        route = listOf(RoutePoint(55.0, 37.0, 0L), RoutePoint(55.001, 37.001, 60_000L)),
                    ),
                    sessionAt(2L, "2024-05-15T10:00:00Z"),
                )

            val bundle =
                management()
                    .buildDataBundle(
                        DataSelection(
                            includeSettings = false,
                            includeRoutes = false,
                            dateRange = DateRange(LocalDate.of(2024, 5, 14), LocalDate.of(2024, 5, 14)),
                        ),
                    ).getOrThrow()

            assertEquals(null, bundle.settings)
            assertEquals(listOf("2024-05-14"), bundle.steps?.map { it.date })
            assertEquals(listOf(1L), bundle.workouts?.map { it.id })
            assertTrue(bundle.workouts.orEmpty().all { it.route.isEmpty() && it.correctedRoute == null })
        }

    @Test
    fun `a JSON export can be read back and applied as an import`() =
        runTest {
            dao.upsert(StepDayEntity("2024-05-15", 300, 0))
            workouts.sessionsFlow.value = listOf(sessionAt(1L, "2024-05-15T10:00:00Z"))
            val file = File(tempFolder.root, "backup.json")
            management().exportDataJson(Uri.fromFile(file).toString()).getOrThrow()

            val plan = management().readDataJson(Uri.fromFile(file).toString()).getOrThrow()

            assertEquals(listOf(StepDay(LocalDate.of(2024, 5, 15), 300)), plan.days)
            assertEquals(listOf(0L), plan.workouts.map { it.id })
            assertTrue(plan.settings != null)

            workouts.sessionsFlow.value = emptyList()
            val summary = management().importData(plan).getOrThrow()

            assertEquals(1, summary.importedDays)
            assertEquals(1, summary.importedWorkouts)
            assertEquals(0, summary.skippedWorkouts)
            assertTrue(summary.settingsApplied)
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

    private fun sessionAt(
        id: Long,
        startedIso: String,
    ): WorkoutSession {
        val started = Instant.parse(startedIso).toEpochMilli()
        return WorkoutSession(
            id = id,
            startedAtEpochMs = started,
            endedAtEpochMs = started + 60_000L,
            activeDurationMs = 60_000L,
            steps = 100,
            distanceMeters = 120f,
            averageSpeedKmh = 6f,
            maxSpeedKmh = 8f,
            stepLengthCm = 71f,
            source = null,
        )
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
        val sessionsFlow = MutableStateFlow<List<WorkoutSession>>(emptyList())
        override val sessions: StateFlow<List<WorkoutSession>> = sessionsFlow
        var deletes = 0
        var failDelete = false

        override suspend fun save(session: WorkoutSession): Result<Long> = Result.success(1L)

        override suspend fun countActive(): Result<Int> = Result.success(sessionsFlow.value.size)

        override suspend fun countInRange(
            fromEpochMs: Long,
            toEpochMs: Long,
        ): Result<Int> = Result.success(sessionsFlow.value.count { it.startedAtEpochMs in fromEpochMs..toEpochMs })

        override suspend fun oldestActiveStart(): Result<Long?> =
            Result.success(sessionsFlow.value.minOfOrNull { it.startedAtEpochMs })

        override suspend fun deleteRange(
            fromEpochMs: Long,
            toEpochMs: Long,
        ): Result<Int> {
            val (removed, kept) = sessionsFlow.value.partition { it.startedAtEpochMs in fromEpochMs..toEpochMs }
            sessionsFlow.value = kept
            return Result.success(removed.size)
        }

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

        fun update(transform: (UserSettings) -> UserSettings) {
            flow.value = transform(flow.value)
        }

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
