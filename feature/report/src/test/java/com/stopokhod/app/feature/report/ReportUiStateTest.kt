package com.stopokhod.app.feature.report

import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.ReportDay
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.StepReport
import com.stopokhod.app.core.model.Weight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class ReportUiStateTest {
    private val today = LocalDate.of(2024, 5, 15)
    private val goal = Goal.of(10_000)

    private fun day(
        offset: Long,
        steps: Int,
    ) = ReportDay(date = today.minusDays(offset), steps = steps, isToday = offset == 0L)

    private fun report(
        week: List<ReportDay>,
        month: List<ReportDay> = week,
    ) = StepReport(
        week = week,
        month = month,
        weekTotal = week.sumOf { it.steps },
        weekAverage = if (week.isEmpty()) 0 else week.sumOf { it.steps } / week.size,
        bestDay = week.maxByOrNull { it.steps }?.takeIf { it.steps > 0 },
    )

    @Test
    fun `the week is scaled against the goal when every day is below it`() {
        val week = (6L downTo 0L).map { day(it, if (it == 0L) 5_000 else 0) }

        val state = report(week).toUiState(goal, Weight.Default, StepLength.Default)

        assertEquals(0.5f, state.week.single { it.isToday }.fraction, TOLERANCE)
        assertEquals(0f, state.week.first { !it.isToday }.fraction, TOLERANCE)
    }

    @Test
    fun `a day above the goal fills the chart`() {
        val week = listOf(day(1, 20_000), day(0, 1_000))

        val state = report(week).toUiState(goal, Weight.Default, StepLength.Default)

        assertEquals(1f, state.week.first().fraction, TOLERANCE)
        assertEquals(0.05f, state.week.last().fraction, TOLERANCE)
    }

    @Test
    fun `the month is newest first and scaled against its busiest day`() {
        val month = listOf(day(1, 4_000), day(0, 2_000))

        val state = report(week = month, month = month).toUiState(goal, Weight.Default, StepLength.Default)

        assertEquals(today, state.month.first().date)
        assertEquals(today.minusDays(1), state.month.last().date)
        assertEquals(1f, state.month.last().fraction, TOLERANCE)
        assertEquals(0.5f, state.month.first().fraction, TOLERANCE)
    }

    @Test
    fun `a month day with a few steps keeps a visible bar`() {
        val month = listOf(day(1, 10_000), day(0, 1))

        val state = report(week = month, month = month).toUiState(goal, Weight.Default, StepLength.Default)

        assertEquals(0.02f, state.month.first().fraction, TOLERANCE)
    }

    @Test
    fun `an empty day has no bar`() {
        val state =
            report(
                week = listOf(day(0, 0)),
                month = listOf(day(0, 0)),
            ).toUiState(goal, Weight.Default, StepLength.Default)

        assertEquals(0f, state.month.single().fraction, TOLERANCE)
        assertEquals(0f, state.week.single().fraction, TOLERANCE)
    }

    @Test
    fun `summary values and the best day are carried over`() {
        val week = listOf(day(2, 3_000), day(1, 1_000), day(0, 500))

        val state = report(week).toUiState(goal, Weight.Default, StepLength.Default)

        assertEquals(4_500, state.weekTotal)
        assertEquals(4_500 / 3, state.weekAverage)
        assertEquals(today.minusDays(2), state.bestDay?.date)
    }

    @Test
    fun `the top days are the three busiest days with steps`() {
        val month =
            listOf(
                day(5, 9_000),
                day(4, 0),
                day(3, 3_000),
                day(2, 7_000),
                day(1, 7_000),
                day(0, 500),
            )

        val state = report(week = month, month = month).toUiState(goal, Weight.Default, StepLength.Default)

        assertEquals(listOf(1, 2, 3), state.topDays.map { it.place })
        assertEquals(listOf(9_000, 7_000, 7_000), state.topDays.map { it.steps })
        assertEquals(listOf(today.minusDays(5), today.minusDays(1), today.minusDays(2)), state.topDays.map { it.date })
    }

    @Test
    fun `fewer than three active days produce only the available places`() {
        val month = listOf(day(2, 0), day(1, 4_000), day(0, 0))

        val state = report(week = month, month = month).toUiState(goal, Weight.Default, StepLength.Default)

        assertEquals(listOf(1), state.topDays.map { it.place })
        assertEquals(today.minusDays(1), state.topDays.single().date)
    }

    @Test
    fun `top day calories use the configured weight and step length`() {
        val month = listOf(day(1, 5_000), day(0, 1_000))

        val state = report(week = month, month = month).toUiState(goal, Weight.of(80f), StepLength.of(100f))

        val top = state.topDays.first()
        assertEquals(today.minusDays(1), top.date)
        assertEquals(200, top.caloriesKcal)
    }

    @Test
    fun `an empty month has no top days`() {
        val month = listOf(day(1, 0), day(0, 0))

        val state = report(week = month, month = month).toUiState(goal, Weight.Default, StepLength.Default)

        assertEquals(emptyList<TopDay>(), state.topDays)
    }

    @Test
    fun `the 30-day calendar maps days to heat levels and pads full weeks`() {
        val month =
            (29 downTo 0).map { daysAgo ->
                val steps =
                    when {
                        daysAgo == 0 -> 12_000
                        daysAgo % 3 == 0 -> 6_000
                        daysAgo % 3 == 1 -> 2_000
                        else -> 0
                    }
                day(daysAgo.toLong(), steps)
            }

        val state =
            report(
                week = month.takeLast(7),
                month = month,
            ).toUiState(goal, Weight.Default, StepLength.Default, locale = Locale.UK)

        assertEquals(0, state.calendar.size % 7)
        val leading =
            (
                month
                    .first()
                    .date.dayOfWeek.value - 1
            ) % 7
        assertEquals(leading, state.calendar.indexOfFirst { it.date != null })
        val todayCell = state.calendar.single { it.isToday }
        assertEquals(HeatLevel.GOAL, todayCell.level)
        assertEquals(120, todayCell.percent)
        assertEquals(12_000, todayCell.steps)
        assertTrue(state.calendar.any { it.level == HeatLevel.MID })
        assertTrue(state.calendar.any { it.level == HeatLevel.LOW })
        assertTrue(state.calendar.any { it.date != null && it.level == HeatLevel.NONE })
        assertTrue(state.calendar.take(leading).all { it.date == null })
    }

    @Test
    fun `an empty month has no calendar cells`() {
        val state = StepReport.Empty.toUiState(goal, Weight.Default, StepLength.Default)

        assertTrue(state.calendar.isEmpty())
    }

    @Test
    fun `the week chart carries the goal line height`() {
        val week = listOf(day(0, 20_000))

        val state = report(week).toUiState(goal, Weight.Default, StepLength.Default)

        assertEquals(0.5f, state.goalFraction, TOLERANCE)
    }

    @Test
    fun `the goal line sits at the top when every day is below the goal`() {
        val state = report(week = listOf(day(0, 5_000))).toUiState(goal, Weight.Default, StepLength.Default)

        assertEquals(1f, state.goalFraction, TOLERANCE)
    }

    @Test
    fun `the weekday order follows the locale first day`() {
        val monday =
            report(
                week = listOf(day(0, 1_000)),
            ).toUiState(goal, Weight.Default, StepLength.Default, locale = Locale.UK)
        val sunday =
            report(
                week = listOf(day(0, 1_000)),
            ).toUiState(goal, Weight.Default, StepLength.Default, locale = Locale.US)

        assertEquals(java.time.DayOfWeek.MONDAY, monday.weekdayOrder.first())
        assertEquals(java.time.DayOfWeek.SUNDAY, sunday.weekdayOrder.first())
    }

    private companion object {
        const val TOLERANCE = 0.0001f
    }

    @Test
    fun `day details use the live row for today and stored history for past days`() {
        val history =
            listOf(
                StepDay(today.minusDays(1), 10_000),
                StepDay(today, 100),
            )
        val todayRow = StepDay(today, 2_000)

        val past = dayDetailOf(today.minusDays(1), history, todayRow, goal, Weight.of(70f), StepLength.of(75f))
        val current = dayDetailOf(today, history, todayRow, goal, Weight.of(70f), StepLength.of(75f))
        val missing = dayDetailOf(today.minusDays(5), history, todayRow, goal, Weight.of(70f), StepLength.of(75f))

        assertEquals(10_000, past.steps)
        assertEquals(100, past.percent)
        assertEquals(7.5f, past.distanceKm, TOLERANCE)
        assertEquals(263, past.caloriesKcal)
        assertEquals(2_000, current.steps)
        assertEquals(20, current.percent)
        assertEquals(0, missing.steps)
        assertEquals(0, missing.percent)
        assertEquals(10_000, missing.goalSteps)
    }

    @Test
    fun `the visible list hides zero-step days unless they are enabled`() {
        val month = listOf(day(2, 0), day(1, 4_000), day(0, 0))

        val hidden =
            report(week = listOf(day(0, 4_000)), month = month)
                .toUiState(goal, Weight.Default, StepLength.Default)
        val shown =
            report(week = listOf(day(0, 4_000)), month = month)
                .toUiState(goal, Weight.Default, StepLength.Default, showEmptyDays = true)

        assertEquals(listOf(today.minusDays(1)), hidden.visibleMonth.map { it.date })
        assertEquals(3, hidden.month.size)
        assertEquals(3, shown.visibleMonth.size)
        assertEquals(true, shown.showEmptyDays)
    }

    @Test
    fun `the selected day defaults to none`() {
        val state = report(week = listOf(day(0, 1_000))).toUiState(goal, Weight.Default, StepLength.Default)

        assertNull(state.selectedDay)
    }
}
