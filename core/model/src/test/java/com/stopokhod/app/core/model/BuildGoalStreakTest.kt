package com.stopokhod.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class BuildGoalStreakTest {
    private val today = LocalDate.of(2024, 5, 15)
    private val goal = Goal.of(10_000)
    private val builder = BuildGoalStreak()

    private fun day(
        date: LocalDate,
        steps: Int,
    ) = StepDay(date, steps)

    @Test
    fun `no history and no steps today is a zero streak`() {
        assertEquals(0, builder.of(emptyList(), day(today, 0), goal))
    }

    @Test
    fun `today reaching the goal starts a streak of one`() {
        assertEquals(1, builder.of(emptyList(), day(today, 10_000), goal))
    }

    @Test
    fun `consecutive goal days including today are counted`() {
        val history =
            listOf(
                day(today.minusDays(1), 12_000),
                day(today.minusDays(2), 10_000),
                day(today.minusDays(3), 9_999),
            )

        assertEquals(3, builder.of(history, day(today, 10_500), goal))
    }

    @Test
    fun `an unfinished today keeps the streak of the previous days`() {
        val history =
            listOf(
                day(today.minusDays(1), 10_000),
                day(today.minusDays(2), 11_000),
                day(today.minusDays(3), 5_000),
            )

        assertEquals(2, builder.of(history, day(today, 4_000), goal))
    }

    @Test
    fun `a missed day breaks the streak`() {
        val history =
            listOf(
                day(today.minusDays(1), 4_000),
                day(today.minusDays(2), 11_000),
                day(today.minusDays(3), 11_000),
            )

        assertEquals(0, builder.of(history, day(today, 4_000), goal))
    }

    @Test
    fun `a missed yesterday is skipped when today reaches the goal`() {
        val history =
            listOf(
                day(today.minusDays(1), 9_999),
                day(today.minusDays(2), 11_000),
            )

        assertEquals(1, builder.of(history, day(today, 10_000), goal))
    }

    @Test
    fun `the stored row for today is ignored in favour of the live value`() {
        val history = listOf(day(today, 0), day(today.minusDays(1), 10_000))

        assertEquals(2, builder.of(history, day(today, 10_000), goal))
    }

    @Test
    fun `a lower goal can extend the streak over previously missed days`() {
        val history =
            listOf(
                day(today.minusDays(1), 6_000),
                day(today.minusDays(2), 5_000),
            )

        assertEquals(2, builder.of(history, day(today, 1_000), Goal.of(5_000)))
    }
}
