package com.stopokhod.app.core.model

import com.stopokhod.app.core.model.StepDay
import java.time.LocalDate

/** Steps of one day inside the report window. */
data class ReportDay(
    val date: LocalDate,
    val steps: Int,
    val isToday: Boolean,
)

/** The report window: the last week summarized, the last month day by day. */
data class StepReport(
    val week: List<ReportDay>,
    val month: List<ReportDay>,
    val weekTotal: Int,
    val weekAverage: Int,
    val bestDay: ReportDay?,
) {
    companion object {
        val Empty = StepReport(week = emptyList(), month = emptyList(), weekTotal = 0, weekAverage = 0, bestDay = null)
    }
}

/**
 * Builds the report from the stored history and today's live row (docs/AUDIT.md A4, A5).
 *
 * Pure: the reference day is passed in instead of being read from the system clock, so the
 * aggregation is deterministic in tests (docs/AUDIT.md A9).
 *
 * @param windowDays length of the day-by-day window, today included
 * @param weekDays length of the summarized week: the last [weekDays] days of the window
 */
class BuildReport(
    private val windowDays: Int = DEFAULT_WINDOW_DAYS,
    private val weekDays: Int = DEFAULT_WEEK_DAYS,
) {
    init {
        require(windowDays > 0) { "The report window must be positive, was $windowDays" }
        require(weekDays in 1..windowDays) { "The week must fit into the window: $weekDays of $windowDays" }
    }

    fun of(
        history: List<StepDay>,
        today: StepDay,
    ): StepReport {
        val stored = history.associate { it.date to it.steps }

        fun day(daysAgo: Long): ReportDay {
            val date = today.date.minusDays(daysAgo)
            return ReportDay(
                date = date,
                // Today's value is live and not necessarily written yet.
                steps = if (daysAgo == 0L) today.steps else stored[date] ?: 0,
                isToday = daysAgo == 0L,
            )
        }

        val month = ((windowDays - 1).toLong() downTo 0L).map(::day)
        val week = month.takeLast(weekDays)
        val total = week.sumOf { it.steps }

        return StepReport(
            week = week,
            month = month,
            weekTotal = total,
            weekAverage = total / week.size,
            bestDay = week.maxByOrNull { it.steps }?.takeIf { it.steps > 0 },
        )
    }

    companion object {
        const val DEFAULT_WINDOW_DAYS = 30
        const val DEFAULT_WEEK_DAYS = 7
    }
}
