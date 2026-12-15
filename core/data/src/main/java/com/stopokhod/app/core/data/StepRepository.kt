package com.stopokhod.app.core.data

import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepDay
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate

/**
 * Single owner of today's steps and of the per-day history.
 *
 * The interface lets screens and ViewModels be tested with hand-written fakes; the Room-backed
 * implementation is [RoomStepRepository] (docs/REFACTOR_PLAN.md R4.1).
 */
interface StepRepository {
    /** Today's row, the only live copy of the counter state. */
    val today: StateFlow<StepDay>

    /** Persisted history in chronological order. */
    val history: StateFlow<List<StepDay>>

    /** Loads persisted state; call once when the process starts. */
    fun initialize()

    /** Closes the stored day if it is not today and starts a fresh day. */
    fun syncDay()

    /** Daily step counter event (`TYPE_STEP_COUNTER`); returns today's step count. */
    fun onRawCounter(
        raw: Float,
        sensitivity: Sensitivity = Sensitivity.Default,
    ): Int

    /** A ready number of steps from the step detector or the accelerometer. */
    fun addSteps(
        delta: Int,
        sensitivity: Sensitivity = Sensitivity.Default,
    ): Int

    /**
     * Replaces today's step count without touching the previous day.
     *
     * The value is clamped to `0..StepDay.MAX_STEPS_PER_DAY`. The raw counter baseline is kept,
     * so subsequent sensor events continue counting from the new value instead of jumping.
     */
    fun setTodaySteps(steps: Int)

    /**
     * Sets the step count of one calendar day: manual correction or a single imported day
     * (docs/REFACTOR_PLAN.md R6.7).
     *
     * For today the live counter is updated too, so the change is visible immediately; the raw
     * sensor baseline is kept so following sensor events continue from the new value. Future days
     * are rejected.
     */
    suspend fun setDaySteps(
        date: LocalDate,
        steps: Int,
    ): Result<Unit>

    /**
     * Overwrites the stored rows for [days] (CSV import); returns the number of written days.
     * Future days are rejected.
     */
    suspend fun importDays(days: List<StepDay>): Result<Int>

    /** Deletes the whole step history and resets today's live counter to zero. */
    suspend fun deleteAll(): Result<Unit>
}
