package com.stopokhod.app.feature.report

import androidx.compose.runtime.Immutable
import com.stopokhod.app.core.model.CalculateMetrics
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.ReportDay
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.StepReport
import com.stopokhod.app.core.model.Weight
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * One bar of the report.
 *
 * [fraction] is the bar height relative to the largest bar of its own section, already clamped to a
 * visible minimum: the composable only draws what the state says (docs/AUDIT.md A4).
 */
@Immutable
data class ReportBar(
    val date: LocalDate,
    val steps: Int,
    val isToday: Boolean,
    val fraction: Float,
)

/** Colour bucket of a calendar cell: how much of the daily goal was reached. */
enum class HeatLevel {
    NONE,
    LOW,
    MID,
    GOAL,
}

/** One day of the 30-day calendar heatmap; [date] is null for leading/trailing blanks. */
@Immutable
data class CalendarCell(
    val date: LocalDate? = null,
    val dayOfMonth: Int = 0,
    val steps: Int = 0,
    val percent: Int = 0,
    val level: HeatLevel = HeatLevel.NONE,
    val isToday: Boolean = false,
)

/** One of the three busiest days of the month; [place] is 1..3 and picks the medal icon. */
@Immutable
data class TopDay(
    val place: Int,
    val date: LocalDate,
    val steps: Int,
    val caloriesKcal: Int,
)

/** Numbers of one day shown in the day-detail sheet; computed in the domain, not in the UI. */
@Immutable
data class DayDetail(
    val date: LocalDate,
    val steps: Int,
    val distanceKm: Float,
    val caloriesKcal: Int,
    val percent: Int,
    val goalSteps: Int,
)

/** Everything the report screen renders; [month] is newest first. */
@Immutable
data class ReportUiState(
    val week: ImmutableList<ReportBar> = persistentListOf(),
    val month: ImmutableList<ReportBar> = persistentListOf(),
    val topDays: ImmutableList<TopDay> = persistentListOf(),
    /** Calendar grid of the 30-day window ordered by [weekdayOrder], padded with blanks. */
    val calendar: ImmutableList<CalendarCell> = persistentListOf(),
    /** Weekday columns in the locale's first-day-of-week order. */
    val weekdayOrder: ImmutableList<DayOfWeek> = DayOfWeek.entries.toImmutableList(),
    /** Height of the daily goal line on the week chart, relative to its full height. */
    val goalFraction: Float = 0f,
    val weekTotal: Int = 0,
    val weekAverage: Int = 0,
    val bestDay: ReportDay? = null,
    /** True when there is not a single recorded step in the visible month. */
    val isEmpty: Boolean = false,
    /** Day picked by tapping a bar, a calendar cell or a row; null when the sheet is closed. */
    val selectedDay: DayDetail? = null,
    /** True when the last manual correction of the selected day could not be saved. */
    val selectedDaySaveFailed: Boolean = false,
    /** True when the 30-day list also shows days with zero steps. */
    val showEmptyDays: Boolean = false,
    /** The days rendered in the 30-day list: [month] without zero-step days unless enabled. */
    val visibleMonth: ImmutableList<ReportBar> = persistentListOf(),
)

/**
 * Maps the domain report to presentation state: bar heights are relative to the section maximum,
 * and the week chart is scaled against the goal so that the bars stay comparable over the week.
 */
fun StepReport.toUiState(
    goal: Goal,
    weight: Weight,
    stepLength: StepLength,
    showEmptyDays: Boolean = false,
    locale: Locale = Locale.getDefault(),
): ReportUiState {
    val firstDay = WeekFields.of(locale).firstDayOfWeek
    val weekdayOrder =
        (0..DAYS_IN_WEEK - 1)
            .map { offset ->
                DayOfWeek.of(((firstDay.value - 1 + offset) % DAYS_IN_WEEK) + 1)
            }.toImmutableList()
    val chartMax = maxOf(week.maxOfOrNull { it.steps } ?: 0, goal.steps).coerceAtLeast(1)
    val monthMax = month.maxOfOrNull { it.steps }?.coerceAtLeast(1) ?: 1
    val monthBars = month.asReversed().map { it.toBar(max = monthMax, minVisible = MIN_MONTH_BAR) }.toImmutableList()

    return ReportUiState(
        week = week.map { it.toBar(max = chartMax, minVisible = MIN_CHART_BAR) }.toImmutableList(),
        month = monthBars,
        topDays = month.topDays(goal = goal, weight = weight, stepLength = stepLength),
        calendar = month.calendar(goal = goal, weight = weight, stepLength = stepLength, firstDay = firstDay),
        weekdayOrder = weekdayOrder,
        goalFraction = goal.steps.toFloat() / chartMax,
        weekTotal = weekTotal,
        weekAverage = weekAverage,
        bestDay = bestDay,
        isEmpty = weekTotal == 0 && month.all { it.steps == 0 },
        showEmptyDays = showEmptyDays,
        visibleMonth = if (showEmptyDays) monthBars else monthBars.filter { it.steps > 0 }.toImmutableList(),
    )
}

/**
 * Numbers of [date] for the day-detail sheet (docs/REFACTOR_PLAN.md R6.5).
 *
 * Today comes from the live row, past days from the stored history; a day without a row is zero.
 */
fun dayDetailOf(
    date: LocalDate,
    history: List<StepDay>,
    today: StepDay,
    goal: Goal,
    weight: Weight,
    stepLength: StepLength,
): DayDetail {
    val steps =
        if (date == today.date) {
            today.steps
        } else {
            history.lastOrNull { it.date == date }?.steps ?: 0
        }
    val metrics = CalculateMetrics().of(steps, goal, weight, stepLength)
    return DayDetail(
        date = date,
        steps = metrics.steps,
        distanceKm = metrics.distanceKm,
        caloriesKcal = metrics.caloriesKcal,
        percent = metrics.percent,
        goalSteps = goal.steps,
    )
}

/** The three busiest days with at least one step; a tie is resolved in favour of the later day. */
private fun List<ReportDay>.topDays(
    goal: Goal,
    weight: Weight,
    stepLength: StepLength,
): ImmutableList<TopDay> {
    val metrics = CalculateMetrics()
    return filter { it.steps > 0 }
        .sortedWith(compareByDescending<ReportDay> { it.steps }.thenByDescending { it.date })
        .take(TOP_DAYS_COUNT)
        .mapIndexed { index, day ->
            TopDay(
                place = index + 1,
                date = day.date,
                steps = day.steps,
                caloriesKcal = metrics.of(day.steps, goal, weight, stepLength).caloriesKcal,
            )
        }.toImmutableList()
}

/** Heatmap grid starting on [firstDay] of the week; blanks align the first day to its weekday column. */
private fun List<ReportDay>.calendar(
    goal: Goal,
    weight: Weight,
    stepLength: StepLength,
    firstDay: DayOfWeek,
): ImmutableList<CalendarCell> {
    if (isEmpty()) return persistentListOf()
    val metrics = CalculateMetrics()
    val leading = (first().date.dayOfWeek.value - firstDay.value + DAYS_IN_WEEK) % DAYS_IN_WEEK
    val cells = ArrayList<CalendarCell>(leading + size + DAYS_IN_WEEK)
    repeat(leading) { cells += CalendarCell() }
    for (day in this) {
        val percent = metrics.of(day.steps, goal, weight, stepLength).percent
        cells +=
            CalendarCell(
                date = day.date,
                dayOfMonth = day.date.dayOfMonth,
                steps = day.steps,
                percent = percent,
                level = heatLevel(day.steps, percent),
                isToday = day.isToday,
            )
    }
    while (cells.size % DAYS_IN_WEEK != 0) cells += CalendarCell()
    return cells.toImmutableList()
}

private fun heatLevel(
    steps: Int,
    percent: Int,
): HeatLevel =
    when {
        steps <= 0 -> HeatLevel.NONE
        percent >= FULL_GOAL_PERCENT -> HeatLevel.GOAL
        percent >= HALF_GOAL_PERCENT -> HeatLevel.MID
        else -> HeatLevel.LOW
    }

private fun ReportDay.toBar(
    max: Int,
    minVisible: Float,
): ReportBar =
    ReportBar(
        date = date,
        steps = steps,
        isToday = isToday,
        fraction = if (steps <= 0) 0f else (steps.toFloat() / max).coerceIn(minVisible, 1f),
    )

/** A day with a few steps must still look different from a day with none. */
private const val MIN_CHART_BAR = 0.02f
private const val MIN_MONTH_BAR = 0.02f
private const val TOP_DAYS_COUNT = 3
private const val DAYS_IN_WEEK = 7
private const val HALF_GOAL_PERCENT = 50
private const val FULL_GOAL_PERCENT = 100
