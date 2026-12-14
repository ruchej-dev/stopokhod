package com.stopokhod.app.core.model

import java.time.LocalDate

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
    ): Update {
        var steps = state.steps
        var lastRaw = state.lastRaw
        var closedDay: LocalDate? = null
        var closedSteps = 0

        // A new day has started: close the previous one.
        if (state.day != null && state.day != day) {
            closedDay = state.day
            closedSteps = steps
            steps = 0
            lastRaw = raw
        }

        val delta: Float =
            when {
                // The very first event: the counter already holds steps that are not ours.
                lastRaw < 0f -> 0f

                // Device reboot: the counter restarted, count from zero.
                raw < lastRaw -> raw

                else -> raw - lastRaw
            }

        if (delta > 0f && delta <= maxDelta) {
            steps += delta.toInt()
        }

        return Update(
            state = State(day = day, steps = steps, lastRaw = raw),
            closedDay = closedDay,
            closedSteps = closedSteps,
        )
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
            state = state.copy(day = day, steps = 0, lastRaw = NO_RAW),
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
            state = State(day = day, steps = steps, lastRaw = state.lastRaw),
            closedDay = closedDay,
            closedSteps = closedSteps,
        )
    }

    companion object {
        /** No raw counter baseline has been observed yet. */
        const val NO_RAW = -1f

        /**
         * Upper bound for a single plausible increment of the cumulative counter.
         * Mirrors [Sensitivity.Default] instead of duplicating the number; real callers pass a
         * sensitivity-based value through [Sensitivity.maxDelta].
         */
        val DEFAULT_MAX_DELTA: Int = Sensitivity.Default.maxDelta()
    }
}
