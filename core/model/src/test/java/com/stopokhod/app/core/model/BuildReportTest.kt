package com.stopokhod.app.core.model

import com.stopokhod.app.core.model.StepDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BuildReportTest {
    private val report = BuildReport()
    private val today = LocalDate.of(2024, 5, 15)
    private val todayRow = StepDay(today, 1_000)

    @Test
    fun `the window ends with today and holds a month and a week`() {
        val result = report.of(history = emptyList(), today = todayRow)

        assertEquals(BuildReport.DEFAULT_WINDOW_DAYS, result.month.size)
        assertEquals(BuildReport.DEFAULT_WEEK_DAYS, result.week.size)
        assertEquals(today, result.month.last().date)
        assertEquals(today, result.week.last().date)
        assertEquals(today.minusDays(29), result.month.first().date)
        assertEquals(1, result.month.count { it.isToday })
    }

    @Test
    fun `today uses the live value, not the stored row`() {
        val stored = listOf(StepDay(today, 10))

        val result = report.of(history = stored, today = todayRow)

        assertEquals(1_000, result.month.last().steps)
    }

    @Test
    fun `days without data count as zero`() {
        val history = listOf(StepDay(today.minusDays(1), 400), StepDay(today.minusDays(3), 100))

        val result = report.of(history = history, today = todayRow)

        assertEquals(400, result.month.single { it.date == today.minusDays(1) }.steps)
        assertEquals(0, result.month.single { it.date == today.minusDays(2) }.steps)
        assertEquals(100, result.month.single { it.date == today.minusDays(3) }.steps)
    }

    @Test
    fun `the week totals only the last seven days`() {
        val history =
            listOf(
                StepDay(today.minusDays(1), 400),
                StepDay(today.minusDays(2), 100),
                // Inside the month window, outside the week: must not be counted.
                StepDay(today.minusDays(10), 5_000),
            )

        val result = report.of(history = history, today = todayRow)

        assertEquals(1_500, result.weekTotal)
        assertEquals(1_500 / 7, result.weekAverage)
    }

    @Test
    fun `the best day is the busiest day of the week`() {
        val history = listOf(StepDay(today.minusDays(1), 2_000), StepDay(today.minusDays(2), 900))

        val result = report.of(history = history, today = todayRow)

        assertEquals(today.minusDays(1), result.bestDay?.date)
        assertEquals(2_000, result.bestDay?.steps)
    }

    @Test
    fun `a week without steps has no best day`() {
        val result = report.of(history = emptyList(), today = StepDay(today, 0))

        assertNull(result.bestDay)
        assertEquals(0, result.weekTotal)
        assertEquals(0, result.weekAverage)
    }

    @Test
    fun `days outside the window are ignored`() {
        val history = listOf(StepDay(today.minusDays(40), 9_999))

        val result = report.of(history = history, today = todayRow)

        assertEquals(1_000, result.weekTotal)
        assertTrue(result.month.none { it.date == today.minusDays(40) })
    }

    @Test
    fun `the window and the week are configurable`() {
        val result = BuildReport(windowDays = 3, weekDays = 2).of(history = emptyList(), today = todayRow)

        assertEquals(3, result.month.size)
        assertEquals(2, result.week.size)
    }

    @Test
    fun `an invalid configuration is rejected`() {
        assertThrows(IllegalArgumentException::class.java) { BuildReport(windowDays = 0) }
        assertThrows(IllegalArgumentException::class.java) { BuildReport(windowDays = 7, weekDays = 8) }
        assertThrows(IllegalArgumentException::class.java) { BuildReport(weekDays = 0) }
    }
}
