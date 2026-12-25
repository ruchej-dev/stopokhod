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
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.AppLanguage
import com.stopokhod.app.core.model.CleanupPreview
import com.stopokhod.app.core.model.CleanupResult
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.DataBundle
import com.stopokhod.app.core.model.DataProtocol
import com.stopokhod.app.core.model.DataProtocolCodec
import com.stopokhod.app.core.model.DateRange
import com.stopokhod.app.core.model.DistanceUnit
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.MapProvider
import com.stopokhod.app.core.model.RouteCorrection
import com.stopokhod.app.core.model.RouteCorrectionPayload
import com.stopokhod.app.core.model.RouteDetail
import com.stopokhod.app.core.model.RouteGpx
import com.stopokhod.app.core.model.RouteKml
import com.stopokhod.app.core.model.RoutePoint
import com.stopokhod.app.core.model.RoutePointPayload
import com.stopokhod.app.core.model.RouteStop
import com.stopokhod.app.core.model.RouteTransport
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.SettingsPayload
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepDayPayload
import com.stopokhod.app.core.model.StepHistoryCsv
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.StorageSpec
import com.stopokhod.app.core.model.StorageSummary
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutLap
import com.stopokhod.app.core.model.WorkoutLapPayload
import com.stopokhod.app.core.model.WorkoutMotionPayload
import com.stopokhod.app.core.model.WorkoutMotionSummary
import com.stopokhod.app.core.model.WorkoutPayload
import com.stopokhod.app.core.model.WorkoutPlanSpec
import com.stopokhod.app.core.model.WorkoutSample
import com.stopokhod.app.core.model.WorkoutSamplePayload
import com.stopokhod.app.core.model.WorkoutSession
import com.stopokhod.app.core.model.WorkoutStopPayload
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
    /** Include recorded raw/corrected route points and correction counters in workouts. */
    val includeRoutes: Boolean = true,
    /** Inclusive calendar-day window for steps and workouts; null means all history. */
    val dateRange: DateRange? = null,
    /** Null means all workouts; an empty set exports no workouts. */
    val workoutIds: Set<Long>? = null,
)

/** Counts shown after a successful full-data export. */
data class DataExportSummary(
    val days: Int,
    val workouts: Int,
    val routes: Int,
)

/** Parsed user-data JSON backup waiting for confirmation. */
data class DataImportPlan(
    val settings: UserSettings?,
    val days: List<StepDay>,
    val workouts: List<WorkoutSession>,
)

/** Result of applying an imported JSON backup. */
data class DataImportSummary(
    val importedDays: Int,
    val importedWorkouts: Int,
    val skippedWorkouts: Int,
    val settingsApplied: Boolean,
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
        stops: List<RouteStop> = emptyList(),
    ): Result<Unit>

    /** Writes a recorded route as a named KML line string into the document URI the user picked. */
    suspend fun exportRouteKml(
        documentUri: String,
        name: String,
        route: List<RoutePoint>,
        startedAtEpochMs: Long,
        stops: List<RouteStop> = emptyList(),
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

    /** Reads and validates a Stopokhod JSON backup without writing anything. */
    suspend fun readDataJson(documentUri: String): Result<DataImportPlan> =
        Result.failure(UnsupportedOperationException("Not implemented"))

    /** Applies a parsed JSON backup: settings if present, step days overwrite, new workouts append. */
    suspend fun importData(plan: DataImportPlan): Result<DataImportSummary> =
        Result.failure(UnsupportedOperationException("Not implemented"))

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
@Suppress("TooGenericExceptionCaught", "TooManyFunctions", "LargeClass")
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
        stops: List<RouteStop>,
    ): Result<Unit> =
        try {
            withContext(ioDispatcher) {
                val gpx = RouteGpx.format(route, name, startedAtEpochMs, stops)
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
            val zone = clock.zone()
            val range = selection.dateRange
            val selected =
                allSessions.filter { session ->
                    (selection.workoutIds == null || session.id in selection.workoutIds) &&
                        (
                            range == null ||
                                range.contains(
                                    Instant.ofEpochMilli(session.startedAtEpochMs).atZone(zone).toLocalDate(),
                                )
                        )
                }
            val settingsPayload =
                if (selection.includeSettings) settings.current().toPayload() else null
            val stepPayloads =
                if (selection.includeSteps) {
                    dao
                        .getAll()
                        .mapNotNull { it.toStepDay() }
                        .filter { range == null || range.contains(it.date) }
                        .map { StepDayPayload(it.date.toString(), it.steps) }
                } else {
                    null
                }
            val workoutPayloads =
                if (selection.includeWorkouts) {
                    selected.map { it.toPayload(includeRoutes = selection.includeRoutes) }
                } else {
                    null
                }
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

    override suspend fun readDataJson(documentUri: String): Result<DataImportPlan> =
        try {
            val text =
                withContext(ioDispatcher) {
                    val stream =
                        contentResolver.openInputStream(documentUri.toUri())
                            ?: throw IOException("Cannot open the selected JSON file for reading")
                    val bytes = stream.use { it.readBytes() }
                    if (bytes.size > MAX_JSON_IMPORT_BYTES) {
                        throw IOException("The selected JSON file is too large")
                    }
                    bytes.toString(Charsets.UTF_8)
                }
            val bundle = DataProtocolCodec.decode(text).getOrThrow()
            if (bundle.protocol != DataProtocol.NAME) {
                throw IllegalArgumentException("Unsupported data protocol: ${bundle.protocol}")
            }
            if (bundle.protocolVersion < 1 || bundle.protocolVersion > DataProtocol.VERSION) {
                throw IllegalArgumentException("Unsupported protocol version: ${bundle.protocolVersion}")
            }
            val today = clock.today()
            val days =
                bundle.steps
                    .orEmpty()
                    .map { payload ->
                        val date = LocalDate.parse(payload.date)
                        if (date.isAfter(today)) {
                            throw IllegalArgumentException("The JSON file contains a future day: $date")
                        }
                        if (payload.steps < 0) {
                            throw IllegalArgumentException("Negative steps for $date")
                        }
                        StepDay(date, payload.steps.coerceAtMost(StepDay.MAX_STEPS_PER_DAY))
                    }.associateBy { it.date }
                    .values
                    .sortedBy { it.date }
            val workouts = bundle.workouts.orEmpty().map { it.toDomain() }
            Result.success(
                DataImportPlan(
                    settings = bundle.settings?.toDomain(),
                    days = days,
                    workouts = workouts,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cannot read the JSON import", e)
            Result.failure(e)
        }

    override suspend fun importData(plan: DataImportPlan): Result<DataImportSummary> =
        try {
            val settingsApplied = plan.settings?.let { settings.applyImported(it).getOrThrow() } != null
            val importedDays =
                if (plan.days.isEmpty()) {
                    0
                } else {
                    steps.importDays(plan.days).getOrThrow()
                }
            val existingKeys =
                workouts
                    .snapshot()
                    .getOrThrow()
                    .map { it.startedAtEpochMs to it.endedAtEpochMs }
                    .toSet()
            val newSessions =
                plan.workouts.filterNot { session ->
                    (session.startedAtEpochMs to session.endedAtEpochMs) in existingKeys
                }
            newSessions.forEach { session -> workouts.save(session.copy(id = 0)).getOrThrow() }
            Result.success(
                DataImportSummary(
                    importedDays = importedDays,
                    importedWorkouts = newSessions.size,
                    skippedWorkouts = plan.workouts.size - newSessions.size,
                    settingsApplied = settingsApplied,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cannot import the JSON data", e)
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
                            stops = session.stops,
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
        stops: List<RouteStop>,
    ): Result<Unit> =
        try {
            withContext(ioDispatcher) {
                val kml = RouteKml.format(route, name, startedAtEpochMs, stops)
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
            recordAccelerometer = recordAccelerometer,
            workoutRemindersEnabled = workoutRemindersEnabled,
            highFrequencyMotionEnabled = highFrequencyMotionEnabled,
        )

    @Suppress("LongMethod")
    private fun WorkoutSession.toPayload(includeRoutes: Boolean = true): WorkoutPayload {
        val correction = if (includeRoutes && route.size > 1) RouteCorrection.correct(route) else null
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
            stops =
                stops.map {
                    WorkoutStopPayload(
                        startElapsedMs = it.startElapsedMs,
                        endElapsedMs = it.endElapsedMs,
                        durationMs = it.durationMs,
                        steps = it.steps,
                        distanceMeters = it.distanceMeters,
                        latitude = it.latitude,
                        longitude = it.longitude,
                        radiusMeters = it.radiusMeters,
                    )
                },
            routeTransport = routeTransport.name,
            routeTransportConfidence = routeTransportConfidence,
            motion =
                WorkoutMotionSummary.of(samples).let { summary ->
                    WorkoutMotionPayload(
                        averageMps2 = summary.averageMps2,
                        peakMps2 = summary.peakMps2,
                        peakCount = summary.peakCount,
                        lateralPeakMps2 = summary.lateralPeakMps2,
                        validated = motionValidated,
                        confirmedDistanceMeters = motionConfirmedDistanceMeters,
                        unconfirmedDistanceMeters = motionUnconfirmedDistanceMeters,
                        confirmedGapMs = motionGapConfirmedMs,
                        unconfirmedGapMs = motionGapUnconfirmedMs,
                    )
                },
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
                        motionMps2 = it.motionMps2,
                        peakMotionMps2 = it.peakMotionMps2,
                        motionPeakCount = it.motionPeakCount,
                        lateralPeakMps2 = it.lateralPeakMps2,
                        motionSampleCount = it.motionSampleCount,
                    )
                },
            route = if (includeRoutes) route.map { it.toPayload() } else emptyList(),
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

    private fun SettingsPayload.toDomain(): UserSettings =
        UserSettings(
            goal = Goal.of(goal),
            weight = Weight.of(weightKg),
            stepLength = StepLength.of(stepLengthCm),
            sensitivity = Sensitivity.of(sensitivity),
            appIcon = AppIcon.entries.firstOrNull { it.name == appIcon } ?: AppIcon.DEFAULT,
            trackingPaused = trackingPaused,
            crashReportsOptOut = crashReportsOptOut,
            analyticsOptIn = analyticsOptIn,
            appLanguage = AppLanguage.entries.firstOrNull { it.name == appLanguage } ?: AppLanguage.DEFAULT,
            mapProvider = MapProvider.entries.firstOrNull { it.name == mapProvider } ?: MapProvider.OPEN_STREET_MAP,
            routeDetail = RouteDetail.entries.firstOrNull { it.name == routeDetail } ?: RouteDetail.NORMAL,
            onboardingCompleted = onboardingCompleted,
            showEmptyDays = showEmptyDays,
            healthConnectEnabled = healthConnectEnabled,
            routeCorrectionEnabled = routeCorrectionEnabled,
            lapLengthMeters = WorkoutPlanSpec.clampLapLength(lapLengthMeters),
            distanceUnit = DistanceUnit.entries.firstOrNull { it.name == distanceUnit } ?: DistanceUnit.KM,
            workoutKind = WorkoutKind.entries.firstOrNull { it.name == workoutKind } ?: WorkoutKind.FREE,
            workoutAutoLap = workoutAutoLap,
            workoutGoalLaps = workoutGoalLaps,
            workoutRecordRoute = workoutRecordRoute,
            workoutUseGpsDistance = workoutUseGpsDistance,
            recordAccelerometer = recordAccelerometer,
            workoutRemindersEnabled = workoutRemindersEnabled,
            highFrequencyMotionEnabled = highFrequencyMotionEnabled,
        )

    @Suppress("LongMethod")
    private fun WorkoutPayload.toDomain(): WorkoutSession =
        WorkoutSession(
            id = 0,
            name = name,
            startedAtEpochMs = startedAtEpochMs,
            endedAtEpochMs = endedAtEpochMs,
            activeDurationMs = activeDurationMs,
            steps = steps,
            distanceMeters = distanceMeters,
            averageSpeedKmh = averageSpeedKmh,
            maxSpeedKmh = maxSpeedKmh,
            stepLengthCm = stepLengthCm,
            source = source?.let { raw -> StepSourceType.entries.firstOrNull { it.name == raw } },
            kind = WorkoutKind.entries.firstOrNull { it.name == kind } ?: WorkoutKind.FREE,
            lapLengthMeters = lapLengthMeters,
            goalLaps = goalLaps,
            usesGpsDistance = usesGpsDistance,
            route =
                route.map {
                    RoutePoint(
                        latitude = it.latitude,
                        longitude = it.longitude,
                        elapsedMs = it.elapsedMs,
                        accuracyMeters = it.accuracyMeters,
                        motionConfirmed = it.motionConfirmed,
                        motionConfidence = it.motionConfidence,
                    )
                },
            laps =
                laps.map {
                    WorkoutLap(
                        index = it.index,
                        durationMs = it.durationMs,
                        steps = it.steps,
                        distanceMeters = it.distanceMeters,
                        averageSpeedKmh = it.averageSpeedKmh,
                    )
                },
            samples =
                samples.map {
                    WorkoutSample(
                        elapsedMs = it.elapsedMs,
                        distanceMeters = it.distanceMeters,
                        speedKmh = it.speedKmh,
                        steps = it.steps,
                        motionMps2 = it.motionMps2,
                        peakMotionMps2 = it.peakMotionMps2,
                        motionPeakCount = it.motionPeakCount,
                        lateralPeakMps2 = it.lateralPeakMps2,
                        motionSampleCount = it.motionSampleCount,
                    )
                },
            stops =
                stops.map {
                    RouteStop(
                        startElapsedMs = it.startElapsedMs,
                        endElapsedMs = it.endElapsedMs,
                        durationMs = it.durationMs,
                        steps = it.steps,
                        distanceMeters = it.distanceMeters,
                        latitude = it.latitude,
                        longitude = it.longitude,
                        radiusMeters = it.radiusMeters,
                    )
                },
            routeTransport = RouteTransport.entries.firstOrNull { it.name == routeTransport } ?: RouteTransport.UNKNOWN,
            routeTransportConfidence = routeTransportConfidence ?: 0f,
            motionValidated = motion?.validated ?: false,
            motionConfirmedDistanceMeters = motion?.confirmedDistanceMeters ?: 0f,
            motionUnconfirmedDistanceMeters = motion?.unconfirmedDistanceMeters ?: 0f,
            motionGapConfirmedMs = motion?.confirmedGapMs ?: 0L,
            motionGapUnconfirmedMs = motion?.unconfirmedGapMs ?: 0L,
        )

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
            motionConfirmed = motionConfirmed,
            motionConfidence = motionConfidence,
        )

    private companion object {
        const val TAG = "DataManagement"

        /** 365 days of `date,steps` fit into a few kilobytes; anything larger is not our export. */
        const val MAX_CSV_CHARS = 1_000_000
    }
}

private const val MAX_JSON_IMPORT_BYTES = 32 * 1024 * 1024
