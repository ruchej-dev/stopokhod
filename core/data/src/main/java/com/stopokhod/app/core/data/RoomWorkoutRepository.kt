package com.stopokhod.app.core.data

import android.util.Log
import androidx.room.withTransaction
import com.stopokhod.app.core.data.local.StopokhodDatabase
import com.stopokhod.app.core.data.local.WorkoutDao
import com.stopokhod.app.core.data.local.toDomain
import com.stopokhod.app.core.data.local.toEntity
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.TrashSpec
import com.stopokhod.app.core.model.WorkoutSession
import com.stopokhod.app.core.model.WorkoutSessionSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate

/**
 * Room-backed workout history: sessions, their laps, chart samples and routes.
 *
 * Deletion is soft: sessions are marked with a deletion timestamp and can be restored until the
 * retention window ends. Failures are logged in English and returned as [Result] so the UI can
 * report them instead of silently losing a finished workout (docs/AGENTS.md §4 rule 9).
 */
@Suppress("TooGenericExceptionCaught", "TooManyFunctions")
class RoomWorkoutRepository
    internal constructor(
        private val dao: WorkoutDao,
        private val database: StopokhodDatabase,
        private val clock: Clock,
        scope: CoroutineScope,
    ) : WorkoutRepository {
        override val sessions: StateFlow<List<WorkoutSession>> =
            dao
                .observeSessions()
                .map { rows -> rows.map { it.toDomain() } }
                .stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

        override val recentSessions: StateFlow<List<WorkoutSession>> =
            dao
                .observeRecentSessions(RECENT_SESSION_LIMIT)
                .map { rows -> rows.map { it.toDomain() } }
                .stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

        override val workoutDays: StateFlow<Map<LocalDate, Int>> =
            dao
                .observeWorkoutStartTimes()
                .map { times ->
                    times
                        .groupingBy { ms -> Instant.ofEpochMilli(ms).atZone(clock.zone()).toLocalDate() }
                        .eachCount()
                }.stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyMap())

        override val activeCount: StateFlow<Int> =
            dao
                .observeActiveSessionCount()
                .stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), 0)

        override val trash: StateFlow<List<WorkoutSession>> =
            dao
                .observeTrash()
                .map { rows -> rows.map { it.toDomain() } }
                .stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

        override suspend fun save(session: WorkoutSession): Result<Long> =
            try {
                val id =
                    database.withTransaction {
                        val sessionId = dao.insertSession(session.toEntity())
                        dao.insertLaps(session.laps.map { it.toEntity(sessionId) })
                        dao.insertSamples(session.samples.map { it.toEntity(sessionId) })
                        dao.insertTrackPoints(
                            session.route.mapIndexed { index, point -> point.toEntity(sessionId, index) },
                        )
                        dao.insertStops(
                            session.stops.mapIndexed { index, stop -> stop.toEntity(sessionId, index) },
                        )
                        sessionId
                    }
                Result.success(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cannot save the workout session", e)
                Result.failure(e)
            }

        override fun observeSession(id: Long): Flow<WorkoutSession?> =
            dao.observeSession(id).map { row -> row?.toDomain() }

        override suspend fun sessionsOn(date: LocalDate): Result<List<WorkoutSession>> =
            try {
                val zone = clock.zone()
                val fromMs = date.atStartOfDay(zone).toInstant().toEpochMilli()
                val toMs =
                    date
                        .plusDays(1)
                        .atStartOfDay(zone)
                        .toInstant()
                        .toEpochMilli() - 1
                Result.success(dao.getSessionsInRange(fromMs, toMs).map { it.toDomain() })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cannot read the workout sessions of $date", e)
                Result.failure(e)
            }

        override suspend fun rename(
            id: Long,
            name: String,
        ): Result<Unit> =
            try {
                val normalized = WorkoutSessionSpec.normalizeName(name)
                if (dao.rename(id, normalized) == 0) {
                    Result.failure(IllegalArgumentException("Workout session $id does not exist"))
                } else {
                    Result.success(Unit)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cannot rename the workout session $id", e)
                Result.failure(e)
            }

        override suspend fun deleteRange(
            fromEpochMs: Long,
            toEpochMs: Long,
        ): Result<Int> =
            try {
                val deleted =
                    database.withTransaction {
                        dao.deleteTrackPointsInRange(fromEpochMs, toEpochMs)
                        dao.deleteSamplesInRange(fromEpochMs, toEpochMs)
                        dao.deleteLapsInRange(fromEpochMs, toEpochMs)
                        dao.deleteStopsInRange(fromEpochMs, toEpochMs)
                        dao.deleteSessionsInRange(fromEpochMs, toEpochMs)
                    }
                Result.success(deleted)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cannot delete workout sessions started in $fromEpochMs..$toEpochMs", e)
                Result.failure(e)
            }

        override suspend fun countActive(): Result<Int> =
            try {
                Result.success(dao.countActiveSessions())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cannot count the workout sessions", e)
                Result.failure(e)
            }

        override suspend fun countInRange(
            fromEpochMs: Long,
            toEpochMs: Long,
        ): Result<Int> =
            try {
                Result.success(dao.countSessionsInRange(fromEpochMs, toEpochMs))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cannot count workout sessions in $fromEpochMs..$toEpochMs", e)
                Result.failure(e)
            }

        override suspend fun oldestActiveStart(): Result<Long?> =
            try {
                Result.success(dao.oldestActiveStartedAt())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cannot read the oldest workout session", e)
                Result.failure(e)
            }

        override suspend fun moveToTrash(id: Long): Result<Unit> =
            try {
                dao.moveToTrash(id, clock.now().toEpochMilli())
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cannot move the workout session $id to trash", e)
                Result.failure(e)
            }

        override suspend fun moveAllToTrash(): Result<Unit> =
            try {
                dao.moveAllToTrash(clock.now().toEpochMilli())
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cannot move the workout history to trash", e)
                Result.failure(e)
            }

        override suspend fun restore(id: Long): Result<Unit> =
            try {
                dao.restore(id)
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cannot restore the workout session $id from trash", e)
                Result.failure(e)
            }

        override suspend fun emptyTrash(): Result<Unit> =
            try {
                database.withTransaction { purgeTrashed(Long.MAX_VALUE) }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cannot empty the workout trash", e)
                Result.failure(e)
            }

        override suspend fun purgeExpired(retentionDays: Int): Result<Int> =
            try {
                val cutoff = TrashSpec.cutoffEpochMs(clock.now().toEpochMilli(), retentionDays)
                val purged = database.withTransaction { purgeTrashed(cutoff) }
                Result.success(purged)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cannot purge expired workout trash", e)
                Result.failure(e)
            }

        override suspend fun snapshot(): Result<List<WorkoutSession>> =
            try {
                Result.success(dao.getAllSessions().map { it.toDomain() })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cannot read the workout sessions", e)
                Result.failure(e)
            }

        override suspend fun deleteAll(): Result<Unit> =
            try {
                database.withTransaction {
                    dao.deleteTrackPoints()
                    dao.deleteSamples()
                    dao.deleteLaps()
                    dao.deleteStops()
                    dao.deleteSessions()
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cannot delete the workout history", e)
                Result.failure(e)
            }

        private suspend fun purgeTrashed(cutoffMs: Long): Int {
            dao.purgeTrackPoints(cutoffMs)
            dao.purgeSamples(cutoffMs)
            dao.purgeLaps(cutoffMs)
            dao.purgeStops(cutoffMs)
            return dao.purgeSessions(cutoffMs)
        }

        private companion object {
            const val TAG = "WorkoutRepository"
            const val STOP_TIMEOUT_MS = 5_000L
            const val RECENT_SESSION_LIMIT = 20
        }
    }
