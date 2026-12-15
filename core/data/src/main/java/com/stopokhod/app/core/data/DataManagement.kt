package com.stopokhod.app.core.data

import android.content.ContentResolver
import android.content.Context
import android.util.Log
import androidx.core.net.toUri
import com.stopokhod.app.core.data.debug.StepDebugRepository
import com.stopokhod.app.core.data.diagnostics.CrashReporting
import com.stopokhod.app.core.data.local.StepDayDao
import com.stopokhod.app.core.data.local.StopokhodDatabase
import com.stopokhod.app.core.data.local.toStepDay
import com.stopokhod.app.core.data.settings.LegacySettings
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.CleanupPreview
import com.stopokhod.app.core.model.CleanupResult
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.DataBundle
import com.stopokhod.app.core.model.DataProtocolCodec
import com.stopokhod.app.core.model.DateRange
import com.stopokhod.app.core.model.RouteCorrection
import com.stopokhod.app.core.model.RouteCorrectionPayload
import com.stopokhod.app.core.model.RouteGpx
import com.stopokhod.app.core.model.RouteKml
import com.stopokhod.app.core.model.RoutePoint
import com.stopokhod.app.core.model.RoutePointPayload
import com.stopokhod.app.core.model.SettingsPayload
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepDayPayload
import com.stopokhod.app.core.model.StepHistoryCsv
import com.stopokhod.app.core.model.StorageSpec
import com.stopokhod.app.core.model.StorageSummary
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutLapPayload
import com.stopokhod.app.core.model.WorkoutPayload
import com.stopokhod.app.core.model.WorkoutSamplePayload
import com.stopokhod.app.core.model.WorkoutSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant
import java.time.LocalDate

/** Which parts of the app data are included in a JSON export (protocol v1). */
data class DataSelection(
    val includeSteps: Boolean = true,
    val includeSettings: Boolean = true,
    val includeWorkouts: Boolean = true,
    /** Null means all workouts; an empty set exports no workouts. */
    val workoutIds: Set<Long>? = null,
)

/** Counts shown after a successful full-data export. */
data class DataExportSummary(
    val days: Int,
    val workouts: Int,
    val routes: Int,
)

/**
 * User-facing data lifecycle: export the step history and delete everything the app stored
 * (docs/AUDIT.md B18, docs/REFACTOR_PLAN.md R5.1).
 *
 * An interface so the settings screen can be tested with a fake; the implementation is
 * [RoomDataManagement].
 */
@Suppress("TooManyFunctions")
interface DataManagement {
    /** Suggested file name for the system "save as" dialog. */
    fun suggestedExportFileName(): String

    /** Writes the full history as CSV into the document URI the user picked. Returns exported days. */
    suspend fun exportHistoryCsv(documentUri: String): Result<Int>

    /**
     * Reads and validates a CSV file exported earlier by [exportHistoryCsv] without writing
     * anything: the settings screen confirms the import before it touches the stored history.
     */
    suspend fun readHistoryCsv(documentUri: String): Result<List<StepDay>>

    /** Writes a recorded route as a named GPX track into the document URI the user picked. */
    suspend fun exportRouteGpx(
        documentUri: String,
        name: String,
        route: List<RoutePoint>,
        startedAtEpochMs: Long,
    ): Result<Unit>

    /** Writes a recorded route as a named KML line string into the document URI the user picked. */
    suspend fun exportRouteKml(
        documentUri: String,
        name: String,
        route: List<RoutePoint>,
        startedAtEpochMs: Long,
    ): Result<Unit> = Result.failure(UnsupportedOperationException("Not implemented"))

    /** Suggested file name for the complete JSON export. */
    fun suggestedDataExportFileName(): String = "stopokhod-export.json"

    /** Suggested file name for the multi-track GPX routes export. */
    fun suggestedAllRoutesFileName(): String = "stopokhod-routes.gpx"

    /** Builds the protocol v1 bundle without writing it (used by the UI and PC tooling). */
    suspend fun buildDataBundle(selection: DataSelection = DataSelection()): Result<DataBundle> =
        Result.failure(UnsupportedOperationException("Not implemented"))

    /** Writes the protocol JSON bundle (all or selected data) into [documentUri]. */
    suspend fun exportDataJson(
        documentUri: String,
        selection: DataSelection = DataSelection(),
    ): Result<DataExportSummary> = Result.failure(UnsupportedOperationException("Not implemented"))

    /** Writes every recorded route (corrected when enabled) as tracks of one GPX file. */
    suspend fun exportAllRoutesGpx(documentUri: String): Result<Int> =
        Result.failure(UnsupportedOperationException("Not implemented"))

    /** Deletes step history, workout history, map tile cache, settings, legacy files and crash report. */
    suspend fun deleteAllData(): Result<Unit>

    /** Current size and row counts of the persisted history, with an archive suggestion flag. */
    suspend fun storageSummary(): Result<StorageSummary> = Result.success(StorageSummary())

    /** Counts what a cleanup of [range] would delete without changing anything. */
    suspend fun cleanupPreview(range: DateRange): Result<CleanupPreview> = Result.success(CleanupPreview())

    /** Permanently deletes step rows and workouts (active and trashed) inside [range]. */
    suspend fun deleteRange(range: DateRange): Result<CleanupResult> = Result.success(CleanupResult())
}

/**
 * [DataManagement] over Room, DataStore and the legacy preferences files.
 *
 * Everything runs off the main thread; failures are logged in English and returned as [Result]
 * so the settings screen can show them instead of silently pretending the action succeeded.
 */
@Suppress("TooGenericExceptionCaught", "TooManyFunctions")
internal class RoomDataManagement(
    private val dao: StepDayDao,
    private val steps: StepRepository,
    private val workouts: WorkoutRepository,
    private val mapTiles: MapTileRepository,
    private val settings: SettingsRepository,
    private val legacySteps: LegacySteps,
    private val legacySettings: LegacySettings,
    private val crashReporting: CrashReporting,
    private val debug: StepDebugRepository,
    private val clock: Clock,
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : DataManagement {
    private val appContext: Context = context.applicationContext
    private val contentResolver: ContentResolver = appContext.contentResolver

    override fun suggestedExportFileName(): String = "stopokhod-history-${clock.today()}.csv"

    override suspend fun exportHistoryCsv(documentUri: String): Result<Int> =
        try {
            val exported =
                withContext(ioDispatcher) {
                    val days = dao.getAll().mapNotNull { it.toStepDay() }
                    val csv = StepHistoryCsv.format(days)
                    val stream =
                        contentResolver.openOutputStream(documentUri.toUri(), "wt")
                            ?: throw IOException("Cannot open the selected document for writing")
                    stream.bufferedWriter(Charsets.UTF_8).use { writer -> writer.write(csv) }
                    days.size
                }
            Result.success(exported)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cannot export the step history", e)
            Result.failure(e)
        }

    override suspend fun readHistoryCsv(documentUri: String): Result<List<StepDay>> =
        try {
            val days =
                withContext(ioDispatcher) {
                    val stream =
                        contentResolver.openInputStream(documentUri.toUri())
                            ?: throw IOException("Cannot open the selected document for reading")
                    val text =
                        stream.bufferedReader(Charsets.UTF_8).use { reader ->
                            val buffer = CharArray(MAX_CSV_CHARS + 1)
                            var read = 0
                            while (read < buffer.size) {
                                val count = reader.read(buffer, read, buffer.size - read)
                                if (count < 0) break
                                read += count
                            }
                            if (read > MAX_CSV_CHARS) {
                                throw IOException("The selected CSV file is too large")
                            }
                            String(buffer, 0, read)
                        }
                    StepHistoryCsv.parse(text).getOrThrow()
                }
            val today = clock.today()
            if (days.any { it.date.isAfter(today) }) {
                Log.w(TAG, "Rejected a CSV import that contains future dates")
                Result.failure(IllegalArgumentException("The CSV file contains future dates"))
            } else {
                Result.success(days)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cannot read the step history CSV", e)
            Result.failure(e)
        }

    override suspend fun exportRouteGpx(
        documentUri: String,
        name: String,
        route: List<RoutePoint>,
        startedAtEpochMs: Long,
    ): Result<Unit> =
        try {
            withContext(ioDispatcher) {
                val gpx = RouteGpx.format(route, name, startedAtEpochMs)
                val stream =
                    contentResolver.openOutputStream(documentUri.toUri(), "wt")
                        ?: throw IOException("Cannot open the selected document for writing")
                stream.bufferedWriter(Charsets.UTF_8).use { writer -> writer.write(gpx) }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cannot export the route GPX", e)
            Result.failure(e)
        }

    override fun suggestedDataExportFileName(): String = "stopokhod-export-${clock.today()}.json"

    override fun suggestedAllRoutesFileName(): String = "stopokhod-routes-${clock.today()}.gpx"

    override suspend fun buildDataBundle(selection: DataSelection): Result<DataBundle> =
        try {
            val allSessions = workouts.snapshot().getOrThrow()
            val selected =
                allSessions.filter { selection.workoutIds == null || it.id in selection.workoutIds }
            val settingsPayload =
                if (selection.includeSettings) settings.current().toPayload() else null
            val stepPayloads =
                if (selection.includeSteps) {
                    dao.getAll().mapNotNull { it.toStepDay() }.map { StepDayPayload(it.date.toString(), it.steps) }
                } else {
                    null
                }
            val workoutPayloads =
                if (selection.includeWorkouts) selected.map { it.toPayload() } else null
            val bundle =
                DataBundle(
                    exportedAtEpochMs = clock.now().toEpochMilli(),
                    settings = settingsPayload,
                    steps = stepPayloads,
                    workouts = workoutPayloads,
                )
            Result.success(bundle)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cannot build the data export bundle", e)
            Result.failure(e)
        }

    override suspend fun exportDataJson(
        documentUri: String,
        selection: DataSelection,
    ): Result<DataExportSummary> =
        try {
            val bundle = buildDataBundle(selection).getOrThrow()
            val text = DataProtocolCodec.encode(bundle)
            withContext(ioDispatcher) {
                val stream =
                    contentResolver.openOutputStream(documentUri.toUri(), "wt")
                        ?: throw IOException("Cannot open the selected document for writing")
                stream.bufferedWriter(Charsets.UTF_8).use { writer -> writer.write(text) }
            }
            Result.success(
                DataExportSummary(
                    days = bundle.steps?.size ?: 0,
                    workouts = bundle.workouts?.size ?: 0,
                    routes = bundle.workouts?.count { (it.correctedRoute ?: it.route).size > 1 } ?: 0,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cannot export the data bundle", e)
            Result.failure(e)
        }

    override suspend fun exportAllRoutesGpx(documentUri: String): Result<Int> =
        try {
            val sessions = workouts.snapshot().getOrThrow()
            val correctionEnabled = settings.current().routeCorrectionEnabled
            val tracks =
                sessions.mapNotNull { session ->
                    val route =
                        if (correctionEnabled && session.route.size > 1) {
                            RouteCorrection.correctRoute(session.route)
                        } else {
                            session.route
                        }
                    if (route.size < 2) {
                        null
                    } else {
                        RouteGpx.Track(
                            name = "Stopokhod ${session.id}",
                            startedAtEpochMs = session.startedAtEpochMs,
                            route = route,
                        )
                    }
                }
            val gpx = RouteGpx.formatMultiple(tracks)
            withContext(ioDispatcher) {
                val stream =
                    contentResolver.openOutputStream(documentUri.toUri(), "wt")
                        ?: throw IOException("Cannot open the selected document for writing")
                stream.bufferedWriter(Charsets.UTF_8).use { writer -> writer.write(gpx) }
            }
            Result.success(tracks.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cannot export all route GPX tracks", e)
            Result.failure(e)
        }

    override suspend fun exportRouteKml(
        documentUri: String,
        name: String,
        route: List<RoutePoint>,
        startedAtEpochMs: Long,
    ): Result<Unit> =
        try {
            withContext(ioDispatcher) {
                val kml = RouteKml.format(route, name, startedAtEpochMs)
                val stream =
                    contentResolver.openOutputStream(documentUri.toUri(), "wt")
                        ?: throw IOException("Cannot open the selected document for writing")
                stream.bufferedWriter(Charsets.UTF_8).use { writer -> writer.write(kml) }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cannot export the route KML", e)
            Result.failure(e)
        }

    override suspend fun storageSummary(): Result<StorageSummary> =
        try {
            val databaseBytes = databaseFileSizeBytes()
            val workoutCount = workouts.countActive().getOrThrow()
            val stepDayCount = dao.countAll()
            val zone = clock.zone()
            val oldestWorkout =
                workouts.oldestActiveStart().getOrThrow()?.let { ms ->
                    Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
                }
            val oldestStep = dao.oldestDate()?.let(LocalDate::parse)
            val summary =
                StorageSummary(
                    databaseBytes = databaseBytes,
                    workoutCount = workoutCount,
                    stepDayCount = stepDayCount,
                    oldestWorkout = oldestWorkout,
                    oldestStep = oldestStep,
                )
            Result.success(
                summary.copy(
                    shouldSuggestArchive = StorageSpec.suggestsArchive(clock.today(), summary),
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cannot read the storage summary", e)
            Result.failure(e)
        }

    override suspend fun cleanupPreview(range: DateRange): Result<CleanupPreview> =
        try {
            val (fromMs, toMs) = range.epochBounds()
            val workoutCount = workouts.countInRange(fromMs, toMs).getOrThrow()
            val stepDayCount = dao.countRange(range.from.toString(), range.toInclusive.toString())
            Result.success(CleanupPreview(workoutCount = workoutCount, stepDayCount = stepDayCount))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cannot preview the cleanup of $range", e)
            Result.failure(e)
        }

    override suspend fun deleteRange(range: DateRange): Result<CleanupResult> =
        try {
            val (fromMs, toMs) = range.epochBounds()
            val deletedWorkouts = workouts.deleteRange(fromMs, toMs).getOrThrow()
            val deletedSteps = dao.deleteRange(range.from.toString(), range.toInclusive.toString())
            Result.success(
                CleanupResult(
                    deletedWorkouts = deletedWorkouts,
                    deletedStepDays = deletedSteps,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cannot clean up the data in $range", e)
            Result.failure(e)
        }

    override suspend fun deleteAllData(): Result<Unit> =
        try {
            val stepsResult = steps.deleteAll()
            if (stepsResult.isFailure) return stepsResult
            val workoutsResult = workouts.deleteAll()
            if (workoutsResult.isFailure) return workoutsResult
            mapTiles.clearCache()
            val settingsResult = settings.resetToDefaults()
            if (settingsResult.isFailure) return settingsResult
            val debugResult = debug.clear()
            if (debugResult.isFailure) return debugResult
            legacySteps.clear()
            legacySettings.clear()
            crashReporting.clear()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cannot delete all user data", e)
            Result.failure(e)
        }

    private fun UserSettings.toPayload(): SettingsPayload =
        SettingsPayload(
            goal = goal.steps,
            weightKg = weight.kilograms,
            stepLengthCm = stepLength.centimeters,
            sensitivity = sensitivity.value,
            appIcon = appIcon.name,
            trackingPaused = trackingPaused,
            crashReportsOptOut = crashReportsOptOut,
            analyticsOptIn = analyticsOptIn,
            appLanguage = appLanguage.name,
            mapProvider = mapProvider.name,
            routeDetail = routeDetail.name,
            routeCorrectionEnabled = routeCorrectionEnabled,
            onboardingCompleted = onboardingCompleted,
            showEmptyDays = showEmptyDays,
            healthConnectEnabled = healthConnectEnabled,
            lapLengthMeters = lapLengthMeters,
            distanceUnit = distanceUnit.name,
            workoutKind = workoutKind.name,
            workoutAutoLap = workoutAutoLap,
            workoutGoalLaps = workoutGoalLaps,
            workoutRecordRoute = workoutRecordRoute,
            workoutUseGpsDistance = workoutUseGpsDistance,
        )

    private fun WorkoutSession.toPayload(): WorkoutPayload {
        val correction = if (route.size > 1) RouteCorrection.correct(route) else null
        return WorkoutPayload(
            id = id,
            name = name,
            startedAtEpochMs = startedAtEpochMs,
            endedAtEpochMs = endedAtEpochMs,
            activeDurationMs = activeDurationMs,
            steps = steps,
            distanceMeters = distanceMeters,
            averageSpeedKmh = averageSpeedKmh,
            maxSpeedKmh = maxSpeedKmh,
            stepLengthCm = stepLengthCm,
            source = source?.name,
            kind = kind.name,
            lapLengthMeters = lapLengthMeters,
            goalLaps = goalLaps,
            usesGpsDistance = usesGpsDistance,
            laps =
                laps.map {
                    WorkoutLapPayload(
                        index = it.index,
                        durationMs = it.durationMs,
                        steps = it.steps,
                        distanceMeters = it.distanceMeters,
                        averageSpeedKmh = it.averageSpeedKmh,
                    )
                },
            samples =
                samples.map {
                    WorkoutSamplePayload(
                        elapsedMs = it.elapsedMs,
                        distanceMeters = it.distanceMeters,
                        speedKmh = it.speedKmh,
                        steps = it.steps,
                    )
                },
            route = route.map { it.toPayload() },
            correctedRoute = correction?.route?.map { it.toPayload() },
            routeCorrection =
                correction?.let {
                    RouteCorrectionPayload(
                        inputPoints = it.inputPoints,
                        acceptedPoints = it.acceptedPoints,
                        rejectedAccuracy = it.rejectedAccuracy,
                        rejectedSpeed = it.rejectedSpeed,
                        rejectedInnovation = it.rejectedInnovation,
                    )
                },
        )
    }

    private fun DateRange.epochBounds(): Pair<Long, Long> {
        val zone = clock.zone()
        val fromMs = from.atStartOfDay(zone).toInstant().toEpochMilli()
        val toMs =
            toInclusive
                .plusDays(1)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli() - 1
        return fromMs to toMs
    }

    private fun databaseFileSizeBytes(): Long {
        val dbFile = appContext.getDatabasePath(StopokhodDatabase.NAME)
        val walFile = java.io.File(dbFile.path + "-wal")
        val shmFile = java.io.File(dbFile.path + "-shm")
        return listOf(dbFile, walFile, shmFile).sumOf { file -> if (file.exists()) file.length() else 0L }
    }

    private fun RoutePoint.toPayload(): RoutePointPayload =
        RoutePointPayload(
            latitude = latitude,
            longitude = longitude,
            elapsedMs = elapsedMs,
            accuracyMeters = accuracyMeters,
        )

    private companion object {
        const val TAG = "DataManagement"

        /** 365 days of `date,steps` fit into a few kilobytes; anything larger is not our export. */
        const val MAX_CSV_CHARS = 1_000_000
    }
}
