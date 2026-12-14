package com.stopokhod.app.feature.report

import androidx.compose.runtime.Immutable
import com.stopokhod.app.core.model.CalculateMetrics
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.ReportDay
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.StepReport
import com.stopokhod.app.core.model.Weight
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.time.LocalDate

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

/** One of the three busiest days of the month; [place] is 1..3 and picks the medal icon. */
@Immutable
data class TopDay(
    val place: Int,
    val date: LocalDate,
    val steps: Int,
    val caloriesKcal: Int,
)

/** Everything the report screen renders; [month] is newest first. */
@Immutable
data class ReportUiState(
    val week: ImmutableList<ReportBar> = persistentListOf(),
    val month: ImmutableList<ReportBar> = persistentListOf(),
    val topDays: ImmutableList<TopDay> = persistentListOf(),
    val weekTotal: Int = 0,
    val weekAverage: Int = 0,
    val bestDay: ReportDay? = null,
    /** True when there is not a single recorded step in the visible month. */
    val isEmpty: Boolean = false,
)

/**
 * Maps the domain report to presentation state: bar heights are relative to the section maximum,
 * and the week chart is scaled against the goal so that the bars stay comparable over the week.
 */
fun StepReport.toUiState(
    goal: Goal,
    weight: Weight,
    stepLength: StepLength,
): ReportUiState {
    val chartMax = maxOf(week.maxOfOrNull { it.steps } ?: 0, goal.steps).coerceAtLeast(1)
    val monthMax = month.maxOfOrNull { it.steps }?.coerceAtLeast(1) ?: 1

    return ReportUiState(
        week = week.map { it.toBar(max = chartMax, minVisible = MIN_CHART_BAR) }.toImmutableList(),
        month = month.asReversed().map { it.toBar(max = monthMax, minVisible = MIN_MONTH_BAR) }.toImmutableList(),
        topDays = month.topDays(goal = goal, weight = weight, stepLength = stepLength),
        weekTotal = weekTotal,
        weekAverage = weekAverage,
        bestDay = bestDay,
        isEmpty = weekTotal == 0 && month.all { it.steps == 0 },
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
private const val MIN_CHART_BAR = 0.05f
private const val MIN_MONTH_BAR = 0.02f
private const val TOP_DAYS_COUNT = 3
