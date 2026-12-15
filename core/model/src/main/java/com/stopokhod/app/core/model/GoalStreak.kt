package com.stopokhod.app.core.model

import java.time.LocalDate

/**
 * Counts the current goal streak: how many consecutive days the daily goal was reached.
 *
 * The streak is derived from the stored history and today's live row instead of being persisted:
 * the goal can change at any time, and a stored counter would either lie about the new goal or
 * need its own migration and invalidation (docs/REFACTOR_PLAN.md R6.3). A day without the goal
 * breaks the streak, and a fresh day starts at zero until the goal is reached again.
 *
 * Today is still in progress, so an unfinished today does not break the streak: the count then
 * runs back from yesterday. Once today reaches the goal it is included immediately.
 */
class BuildGoalStreak {
    fun of(
        history: List<StepDay>,
        today: StepDay,
        goal: Goal,
    ): Int {
        val stored = history.associate { it.date to it.steps }
        var date = if (today.steps >= goal.steps) today.date else today.date.minusDays(1)
        var streak = 0
        while (streak < MAX_STREAK_DAYS && stepsOn(date, stored, today) >= goal.steps) {
            streak++
            date = date.minusDays(1)
        }
        return streak
    }

    private fun stepsOn(
        date: LocalDate,
        stored: Map<LocalDate, Int>,
        today: StepDay,
    ): Int = if (date == today.date) today.steps else stored[date] ?: 0

    private companion object {
        /** History is capped at 365 days; the bound also protects a loop over corrupted rows. */
        const val MAX_STREAK_DAYS = 366
    }
}
