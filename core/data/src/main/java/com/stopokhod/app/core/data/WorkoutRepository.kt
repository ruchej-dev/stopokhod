package com.stopokhod.app.core.data

import com.stopokhod.app.core.model.WorkoutSession
import kotlinx.coroutines.flow.StateFlow

/**
 * Single owner of the saved workout history.
 *
 * An interface so screens and ViewModels can be tested with hand-written fakes; the Room-backed
 * implementation is [RoomWorkoutRepository].
 */
interface WorkoutRepository {
    /** Saved sessions, newest first, including laps and chart samples. */
    val sessions: StateFlow<List<WorkoutSession>>

    /** Persists a finished session with its laps and samples; returns the assigned id. */
    suspend fun save(session: WorkoutSession): Result<Long>

    /** Deletes one saved session with its laps, chart samples and route. */
    suspend fun delete(id: Long): Result<Unit>

    /** Deletes the whole workout history. */
    suspend fun deleteAll(): Result<Unit>
}
