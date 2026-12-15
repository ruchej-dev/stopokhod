package com.stopokhod.app.core.data

import com.stopokhod.app.core.model.WorkoutSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneId

/**
 * Single owner of the saved workout history and its trash bin.
 *
 * An interface so screens and ViewModels can be tested with hand-written fakes; the Room-backed
 * implementation is [RoomWorkoutRepository].
 */
@Suppress("TooManyFunctions")
interface WorkoutRepository {
    /** Active saved sessions, newest first, including laps, chart samples and routes. */
    val sessions: StateFlow<List<WorkoutSession>>

    /** Recent active sessions with details; the Workout tab avoids loading the whole history. */
    val recentSessions: StateFlow<List<WorkoutSession>>
        get() = sessions

    /** Number of active sessions per calendar day, used by the history calendar. */
    val workoutDays: StateFlow<Map<LocalDate, Int>>
        get() = EMPTY_WORKOUT_DAYS

    /** Number of active sessions; avoids loading every session with details just to show a count. */
    val activeCount: StateFlow<Int>
        get() = EMPTY_ACTIVE_COUNT

    /** Observes one active session by id, or null when it does not exist. */
    fun observeSession(id: Long): Flow<WorkoutSession?> = sessions.map { list -> list.firstOrNull { it.id == id } }

    /** Sessions waiting in the trash, most recently deleted first. */
    val trash: StateFlow<List<WorkoutSession>>
        get() = EMPTY_TRASH

    /** Persists a finished session with its laps and samples; returns the assigned id. */
    suspend fun save(session: WorkoutSession): Result<Long>

    /** Renames one active session; a blank name clears it. */
    suspend fun rename(
        id: Long,
        name: String,
    ): Result<Unit> = Result.success(Unit)

    /** Active sessions of one calendar day in the device time zone. */
    suspend fun sessionsOn(date: LocalDate): Result<List<WorkoutSession>> {
        val zone = ZoneId.systemDefault()
        val fromMs = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val toMs =
            date
                .plusDays(1)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli() - 1
        return Result.success(
            sessions.value.filter { it.startedAtEpochMs in fromMs..toMs },
        )
    }

    /** Permanently deletes active and trashed sessions started inside the epoch range. */
    suspend fun deleteRange(
        fromEpochMs: Long,
        toEpochMs: Long,
    ): Result<Int> = Result.success(0)

    /** Count of active sessions. */
    suspend fun countActive(): Result<Int> = Result.success(sessions.value.size)

    /** Count of all sessions (including trash) started inside the epoch range. */
    suspend fun countInRange(
        fromEpochMs: Long,
        toEpochMs: Long,
    ): Result<Int> = Result.success(0)

    /** Start timestamp of the oldest active session, or null when history is empty. */
    suspend fun oldestActiveStart(): Result<Long?> = Result.success(sessions.value.minOfOrNull { it.startedAtEpochMs })

    /** Moves one active session into the trash without destroying its route. */
    suspend fun moveToTrash(id: Long): Result<Unit> = Result.success(Unit)

    /** Moves every active session into the trash. */
    suspend fun moveAllToTrash(): Result<Unit> = Result.success(Unit)

    /** Restores a trashed session back to history. */
    suspend fun restore(id: Long): Result<Unit> = Result.success(Unit)

    /** Permanently deletes every session currently in the trash. */
    suspend fun emptyTrash(): Result<Unit> = Result.success(Unit)

    /** Permanently deletes sessions whose trash retention window has expired. Returns purged count. */
    suspend fun purgeExpired(retentionDays: Int): Result<Int> = Result.success(0)

    /** Permanently deletes the whole workout history, including the trash. */
    suspend fun deleteAll(): Result<Unit>

    /** Reads the active sessions synchronously for export or debug tooling; excludes the trash. */
    suspend fun snapshot(): Result<List<WorkoutSession>> = Result.success(sessions.value)
}

private val EMPTY_TRASH = MutableStateFlow<List<WorkoutSession>>(emptyList())
private val EMPTY_WORKOUT_DAYS = MutableStateFlow<Map<LocalDate, Int>>(emptyMap())
private val EMPTY_ACTIVE_COUNT = MutableStateFlow(0)
