package com.stopokhod.app.core.data

import android.content.ContentResolver
import android.content.Context
import android.util.Log
import androidx.core.net.toUri
import com.stopokhod.app.core.data.debug.StepDebugRepository
import com.stopokhod.app.core.data.diagnostics.CrashReporting
import com.stopokhod.app.core.data.local.StepDayDao
import com.stopokhod.app.core.data.local.toStepDay
import com.stopokhod.app.core.data.settings.LegacySettings
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.RouteGpx
import com.stopokhod.app.core.model.RoutePoint
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepHistoryCsv
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * User-facing data lifecycle: export the step history and delete everything the app stored
 * (docs/AUDIT.md B18, docs/REFACTOR_PLAN.md R5.1).
 *
 * An interface so the settings screen can be tested with a fake; the implementation is
 * [RoomDataManagement].
 */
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

    /** Deletes step history, workout history, map tile cache, settings, legacy files and crash report. */
    suspend fun deleteAllData(): Result<Unit>
}

/**
 * [DataManagement] over Room, DataStore and the legacy preferences files.
 *
 * Everything runs off the main thread; failures are logged in English and returned as [Result]
 * so the settings screen can show them instead of silently pretending the action succeeded.
 */
@Suppress("TooGenericExceptionCaught")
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
    private val contentResolver: ContentResolver = context.applicationContext.contentResolver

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

    private companion object {
        const val TAG = "DataManagement"

        /** 365 days of `date,steps` fit into a few kilobytes; anything larger is not our export. */
        const val MAX_CSV_CHARS = 1_000_000
    }
}
