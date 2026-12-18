package com.stopokhod.app.core.model

import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Pure step counting logic: no Android dependencies, fully unit-tested.
 *
 * Two inputs are supported:
 *  - [onRaw]   — cumulative counter (`TYPE_STEP_COUNTER`): deltas are computed here, including
 *                counter resets after a reboot and day rollover;
 *  - [onDelta] — the source already reports a number of steps (step detector, accelerometer):
 *                only the day boundary has to be handled.
 *
 * Day rollover is also handled explicitly by [onDayChange] so that a new day is recorded even
 * when no sensor event arrives (see docs/AUDIT.md P0-3).
 */
class StepCounter {
    data class State(
        val day: LocalDate? = null,
        val steps: Int = 0,
        /** Last raw value of the cumulative counter, or [NO_RAW] when there is no baseline yet. */
        val lastRaw: Float = NO_RAW,
        /** Monotonic elapsed-realtime of the last raw event, or [NO_TIME] when unknown. */
        val lastRawAtMs: Long = NO_TIME,
    )

    data class Update(
        val state: State,
        /** Day closed by this update (to be written to history), or null. */
        val closedDay: LocalDate? = null,
        val closedSteps: Int = 0,
    )

    fun onRaw(
        state: State,
        raw: Float,
        day: LocalDate,
        maxDelta: Int = DEFAULT_MAX_DELTA,
        elapsedRealtimeMs: Long = NO_TIME,
        maxStepsPerSecond: Double = MAX_STEPS_PER_SECOND,
        burstAllowance: Int = STEP_BURST_ALLOWANCE,
    ): Update {
        val hasCurrentTime = elapsedRealtimeMs != NO_TIME
        if (state.day != null && state.day != day) {
            return Update(
                state =
                    State(
                        day = day,
                        steps = 0,
                        lastRaw = raw,
                        lastRawAtMs = if (hasCurrentTime) elapsedRealtimeMs else NO_TIME,
                    ),
                closedDay = state.day,
                closedSteps = state.steps,
            )
        }
        val delta =
            rawDelta(
                state = state,
                raw = raw,
                elapsedRealtimeMs = elapsedRealtimeMs,
                hasCurrentTime = hasCurrentTime,
                maxDelta = maxDelta,
                maxStepsPerSecond = maxStepsPerSecond,
                burstAllowance = burstAllowance,
            )
        return Update(
            state =
                State(
                    day = day,
                    steps = state.steps + delta,
                    lastRaw = raw,
                    lastRawAtMs = if (hasCurrentTime) elapsedRealtimeMs else state.lastRawAtMs,
                ),
        )
    }

    private fun rawDelta(
        state: State,
        raw: Float,
        elapsedRealtimeMs: Long,
        hasCurrentTime: Boolean,
        maxDelta: Int,
        maxStepsPerSecond: Double,
        burstAllowance: Int,
    ): Int {
        val previousRaw = state.lastRaw
        val previousAt = state.lastRawAtMs
        val clockWentBack = hasCurrentTime && previousAt != NO_TIME && elapsedRealtimeMs < previousAt
        return when {
            previousRaw < 0f -> {
                0
            }

            raw < previousRaw -> {
                rebootDelta(
                    raw = raw,
                    elapsedRealtimeMs = elapsedRealtimeMs,
                    clockWentBack = hasCurrentTime && clockWentBack,
                    maxDelta = maxDelta,
                    maxStepsPerSecond = maxStepsPerSecond,
                    burstAllowance = burstAllowance,
                )
            }

            clockWentBack -> {
                0
            }

            else -> {
                val allowed =
                    if (hasCurrentTime && previousAt != NO_TIME) {
                        plausibleSteps(
                            elapsedMs = elapsedRealtimeMs - previousAt,
                            maxDelta = maxDelta,
                            maxStepsPerSecond = maxStepsPerSecond,
                            burstAllowance = burstAllowance,
                        )
                    } else {
                        maxDelta
                    }
                val rawDelta = (raw - previousRaw).toInt()
                if (rawDelta in 1..allowed) rawDelta else 0
            }
        }
    }

    private fun rebootDelta(
        raw: Float,
        elapsedRealtimeMs: Long,
        clockWentBack: Boolean,
        maxDelta: Int,
        maxStepsPerSecond: Double,
        burstAllowance: Int,
    ): Int {
        if (!clockWentBack) return 0
        val plausible =
            plausibleSteps(
                elapsedMs = elapsedRealtimeMs,
                maxDelta = maxDelta,
                maxStepsPerSecond = maxStepsPerSecond,
                burstAllowance = burstAllowance,
            )
        return if (raw > 0f && raw <= plausible) raw.toInt() else 0
    }

    private fun plausibleSteps(
        elapsedMs: Long,
        maxDelta: Int,
        maxStepsPerSecond: Double,
        burstAllowance: Int,
    ): Int {
        val seconds = max(0L, elapsedMs).toDouble() / MILLIS_PER_SECOND
        val byTime = ceil(seconds * maxStepsPerSecond).toInt() + burstAllowance
        return min(maxDelta, max(1, byTime))
    }

    /**
     * Rolls the state over to [day] when the day changed but no sensor event was delivered
     * (app opened on a new day, midnight while the process is alive, time zone change).
     *
     * The previous day is closed for history, today's steps start at zero, and [State.lastRaw]
     * is invalidated so the first event of the new day cannot count the gap since the last one.
     */
    fun onDayChange(
        state: State,
        day: LocalDate,
    ): Update {
        if (state.day == null) return Update(state.copy(day = day))
        if (state.day == day) return Update(state)

        return Update(
            state = state.copy(day = day, steps = 0, lastRaw = NO_RAW, lastRawAtMs = NO_TIME),
            closedDay = state.day,
            closedSteps = state.steps,
        )
    }

    fun onDelta(
        state: State,
        delta: Int,
        day: LocalDate,
        maxDelta: Int = DEFAULT_MAX_DELTA,
    ): Update {
        var steps = state.steps
        var closedDay: LocalDate? = null
        var closedSteps = 0

        if (state.day != null && state.day != day) {
            closedDay = state.day
            closedSteps = steps
            steps = 0
        }

        steps += delta.coerceIn(0, maxDelta)

        return Update(
            state =
                State(
                    day = day,
                    steps = steps,
                    lastRaw = state.lastRaw,
                    lastRawAtMs = state.lastRawAtMs,
                ),
            closedDay = closedDay,
            closedSteps = closedSteps,
        )
    }

    companion object {
        /** No raw counter baseline has been observed yet. */
        const val NO_RAW = -1f

        /** Monotonic timestamp is unknown (for example legacy data or a test without a clock). */
        const val NO_TIME = -1L

        /** Fast walking/light running cadence; a healthy pedestrian cannot exceed this. */
        const val MAX_STEPS_PER_SECOND = 4.0

        /** Allows a short sensor batch without rejecting real steps. */
        const val STEP_BURST_ALLOWANCE = 10

        private const val MILLIS_PER_SECOND = 1_000L

        /**
         * Upper bound for a single plausible increment of the cumulative counter.
         * Mirrors [Sensitivity.Default] instead of duplicating the number; real callers pass a
         * sensitivity-based value through [Sensitivity.maxDelta].
         */
        val DEFAULT_MAX_DELTA: Int = Sensitivity.Default.maxDelta()
    }
}
