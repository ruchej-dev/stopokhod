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

    @Transaction
    @Query("SELECT * FROM workout_session ORDER BY started_at_ms DESC")
    fun observeSessions(): Flow<List<WorkoutSessionWithDetails>>

    @Query("DELETE FROM workout_sample")
    suspend fun deleteSamples()

    @Query("DELETE FROM workout_track_point")
    suspend fun deleteTrackPoints()

    @Query("DELETE FROM workout_lap")
    suspend fun deleteLaps()

    @Query("DELETE FROM workout_sample WHERE session_id = :sessionId")
    suspend fun deleteSamplesForSession(sessionId: Long)

    @Query("DELETE FROM workout_track_point WHERE session_id = :sessionId")
    suspend fun deleteTrackPointsForSession(sessionId: Long)

    @Query("DELETE FROM workout_lap WHERE session_id = :sessionId")
    suspend fun deleteLapsForSession(sessionId: Long)

    @Query("DELETE FROM workout_session WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Long)

    @Query("DELETE FROM workout_session")
    suspend fun deleteSessions()
}
