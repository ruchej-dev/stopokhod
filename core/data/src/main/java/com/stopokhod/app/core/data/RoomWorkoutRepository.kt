package com.stopokhod.app.core.data

import android.util.Log
import androidx.room.withTransaction
import com.stopokhod.app.core.data.local.StopokhodDatabase
import com.stopokhod.app.core.data.local.WorkoutDao
import com.stopokhod.app.core.data.local.toDomain
import com.stopokhod.app.core.data.local.toEntity
import com.stopokhod.app.core.model.WorkoutSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Room-backed workout history: sessions, their laps and chart samples.
 *
 * Failures are logged in English and returned as [Result] so the UI can report them instead of
 * silently losing a finished workout (docs/AGENTS.md §4 rule 9).
 */
@Suppress("TooGenericExceptionCaught")
class RoomWorkoutRepository
    internal constructor(
        private val dao: WorkoutDao,
        private val database: StopokhodDatabase,
        scope: CoroutineScope,
    ) : WorkoutRepository {
        override val sessions: StateFlow<List<WorkoutSession>> =
            dao
                .observeSessions()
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
                        sessionId
                    }
                Result.success(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cannot save the workout session", e)
                Result.failure(e)
            }

        override suspend fun delete(id: Long): Result<Unit> =
            try {
                database.withTransaction {
                    dao.deleteTrackPointsForSession(id)
                    dao.deleteSamplesForSession(id)
                    dao.deleteLapsForSession(id)
                    dao.deleteSession(id)
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cannot delete the workout session $id", e)
                Result.failure(e)
            }

        override suspend fun deleteAll(): Result<Unit> =
            try {
                database.withTransaction {
                    dao.deleteTrackPoints()
                    dao.deleteSamples()
                    dao.deleteLaps()
                    dao.deleteSessions()
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cannot delete the workout history", e)
                Result.failure(e)
            }

        private companion object {
            const val TAG = "WorkoutRepository"
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
