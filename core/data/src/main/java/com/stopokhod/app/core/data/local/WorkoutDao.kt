package com.stopokhod.app.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Suppress("TooManyFunctions")
@Dao
internal interface WorkoutDao {
    @Insert
    suspend fun insertSession(session: WorkoutSessionEntity): Long

    @Insert
    suspend fun insertLaps(laps: List<WorkoutLapEntity>)

    @Insert
    suspend fun insertSamples(samples: List<WorkoutSampleEntity>)

    @Insert
    suspend fun insertTrackPoints(points: List<WorkoutTrackPointEntity>)

    @Insert
    suspend fun insertStops(stops: List<WorkoutStopEntity>)

    @Transaction
    @Query("SELECT * FROM workout_session WHERE deleted_at_ms IS NULL ORDER BY started_at_ms DESC")
    fun observeSessions(): Flow<List<WorkoutSessionWithDetails>>

    /** Lightweight source of workout dates for the history calendar (no relations). */
    @Query("SELECT started_at_ms FROM workout_session WHERE deleted_at_ms IS NULL ORDER BY started_at_ms")
    fun observeWorkoutStartTimes(): Flow<List<Long>>

    /** Most recent sessions with details, used by the Workout tab instead of loading all history. */
    @Transaction
    @Query("SELECT * FROM workout_session WHERE deleted_at_ms IS NULL ORDER BY started_at_ms DESC LIMIT :limit")
    fun observeRecentSessions(limit: Int): Flow<List<WorkoutSessionWithDetails>>

    @Transaction
    @Query("SELECT * FROM workout_session WHERE id = :sessionId AND deleted_at_ms IS NULL")
    fun observeSession(sessionId: Long): Flow<WorkoutSessionWithDetails?>

    @Transaction
    @Query(
        "SELECT * FROM workout_session WHERE deleted_at_ms IS NULL " +
            "AND started_at_ms BETWEEN :fromMs AND :toMs ORDER BY started_at_ms DESC",
    )
    suspend fun getSessionsInRange(
        fromMs: Long,
        toMs: Long,
    ): List<WorkoutSessionWithDetails>

    @Query("UPDATE workout_session SET name = :name WHERE id = :sessionId AND deleted_at_ms IS NULL")
    suspend fun rename(
        sessionId: Long,
        name: String?,
    ): Int

    @Query("SELECT COUNT(*) FROM workout_session WHERE deleted_at_ms IS NULL")
    suspend fun countActiveSessions(): Int

    @Query("SELECT COUNT(*) FROM workout_session WHERE deleted_at_ms IS NULL")
    fun observeActiveSessionCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM workout_session WHERE started_at_ms BETWEEN :fromMs AND :toMs")
    suspend fun countSessionsInRange(
        fromMs: Long,
        toMs: Long,
    ): Int

    @Query("SELECT MIN(started_at_ms) FROM workout_session WHERE deleted_at_ms IS NULL")
    suspend fun oldestActiveStartedAt(): Long?

    @Transaction
    @Query(
        "SELECT * FROM workout_session WHERE deleted_at_ms IS NOT NULL " +
            "ORDER BY deleted_at_ms DESC, started_at_ms DESC",
    )
    fun observeTrash(): Flow<List<WorkoutSessionWithDetails>>

    @Transaction
    @Query("SELECT * FROM workout_session WHERE deleted_at_ms IS NULL ORDER BY started_at_ms DESC")
    suspend fun getAllSessions(): List<WorkoutSessionWithDetails>

    @Query("UPDATE workout_session SET deleted_at_ms = :deletedAtMs WHERE id = :sessionId AND deleted_at_ms IS NULL")
    suspend fun moveToTrash(
        sessionId: Long,
        deletedAtMs: Long,
    ): Int

    @Query("UPDATE workout_session SET deleted_at_ms = :deletedAtMs WHERE deleted_at_ms IS NULL")
    suspend fun moveAllToTrash(deletedAtMs: Long): Int

    @Query("UPDATE workout_session SET deleted_at_ms = NULL WHERE id = :sessionId AND deleted_at_ms IS NOT NULL")
    suspend fun restore(sessionId: Long): Int

    @Query(
        "DELETE FROM workout_track_point WHERE session_id IN " +
            "(SELECT id FROM workout_session WHERE deleted_at_ms IS NOT NULL AND deleted_at_ms <= :cutoffMs)",
    )
    suspend fun purgeTrackPoints(cutoffMs: Long)

    @Query(
        "DELETE FROM workout_sample WHERE session_id IN " +
            "(SELECT id FROM workout_session WHERE deleted_at_ms IS NOT NULL AND deleted_at_ms <= :cutoffMs)",
    )
    suspend fun purgeSamples(cutoffMs: Long)

    @Query(
        "DELETE FROM workout_lap WHERE session_id IN " +
            "(SELECT id FROM workout_session WHERE deleted_at_ms IS NOT NULL AND deleted_at_ms <= :cutoffMs)",
    )
    suspend fun purgeLaps(cutoffMs: Long)

    @Query(
        "DELETE FROM workout_stop WHERE session_id IN " +
            "(SELECT id FROM workout_session WHERE deleted_at_ms IS NOT NULL AND deleted_at_ms <= :cutoffMs)",
    )
    suspend fun purgeStops(cutoffMs: Long)

    @Query("DELETE FROM workout_session WHERE deleted_at_ms IS NOT NULL AND deleted_at_ms <= :cutoffMs")
    suspend fun purgeSessions(cutoffMs: Long): Int

    @Query(
        "DELETE FROM workout_track_point WHERE session_id IN " +
            "(SELECT id FROM workout_session WHERE started_at_ms BETWEEN :fromMs AND :toMs)",
    )
    suspend fun deleteTrackPointsInRange(
        fromMs: Long,
        toMs: Long,
    )

    @Query(
        "DELETE FROM workout_sample WHERE session_id IN " +
            "(SELECT id FROM workout_session WHERE started_at_ms BETWEEN :fromMs AND :toMs)",
    )
    suspend fun deleteSamplesInRange(
        fromMs: Long,
        toMs: Long,
    )

    @Query(
        "DELETE FROM workout_lap WHERE session_id IN " +
            "(SELECT id FROM workout_session WHERE started_at_ms BETWEEN :fromMs AND :toMs)",
    )
    suspend fun deleteLapsInRange(
        fromMs: Long,
        toMs: Long,
    )

    @Query(
        "DELETE FROM workout_stop WHERE session_id IN " +
            "(SELECT id FROM workout_session WHERE started_at_ms BETWEEN :fromMs AND :toMs)",
    )
    suspend fun deleteStopsInRange(
        fromMs: Long,
        toMs: Long,
    )

    @Query("DELETE FROM workout_session WHERE started_at_ms BETWEEN :fromMs AND :toMs")
    suspend fun deleteSessionsInRange(
        fromMs: Long,
        toMs: Long,
    ): Int

    @Query("DELETE FROM workout_sample")
    suspend fun deleteSamples()

    @Query("DELETE FROM workout_track_point")
    suspend fun deleteTrackPoints()

    @Query("DELETE FROM workout_lap")
    suspend fun deleteLaps()

    @Query("DELETE FROM workout_stop")
    suspend fun deleteStops()

    @Query("DELETE FROM workout_session")
    suspend fun deleteSessions()
}
