package com.stopokhod.app.feature.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatDate
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.designsystem.formatLongDate
import com.stopokhod.app.core.designsystem.formatMonthYear
import com.stopokhod.app.core.designsystem.formatWeekdayShort
import com.stopokhod.app.core.designsystem.theme.Dimensions
import com.stopokhod.app.core.designsystem.theme.Spacing
import com.stopokhod.app.core.model.DistanceUnit
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.WeekFields
import java.util.Locale

/** One cell of the history month calendar; [date] is null for leading/trailing blanks. */
data class MonthCell(
    val date: LocalDate? = null,
    val count: Int = 0,
    val isToday: Boolean = false,
)

/** Builds the calendar grid in the locale's first-day-of-week order with padding blanks. */
internal fun buildMonthCells(
    month: YearMonth,
    days: Map<LocalDate, Int>,
    firstDay: DayOfWeek,
    today: LocalDate,
): List<MonthCell> {
    val first = month.atDay(1)
    val leading = (first.dayOfWeek.value - firstDay.value + DAYS_IN_WEEK) % DAYS_IN_WEEK
    val cells = ArrayList<MonthCell>(leading + month.lengthOfMonth() + DAYS_IN_WEEK)
    repeat(leading) { cells += MonthCell() }
    for (day in 1..month.lengthOfMonth()) {
        val date = month.atDay(day)
        cells += MonthCell(date = date, count = days[date] ?: 0, isToday = date == today)
    }
    while (cells.size % DAYS_IN_WEEK != 0) cells += MonthCell()
    return cells
}

@Suppress("LongMethod")
@Composable
fun WorkoutHistoryScreen(
    state: WorkoutHistoryUi,
    distanceUnit: DistanceUnit,
    onBack: () -> Unit,
    onPrevMonth: () -> Unit = {},
    onNextMonth: () -> Unit = {},
    onSelectDate: (LocalDate) -> Unit = {},
    onOpenSession: (Long) -> Unit = {},
) {
    val locale = currentLocale()
    val firstDay = remember(locale) { WeekFields.of(locale).firstDayOfWeek }
    val weekdayOrder =
        remember(firstDay) {
            (0 until DAYS_IN_WEEK).map { offset -> DayOfWeek.of(((firstDay.value - 1 + offset) % DAYS_IN_WEEK) + 1) }
        }
    val cells =
        remember(state.month, state.days, firstDay, state.today) {
            buildMonthCells(state.month, state.days, firstDay, state.today)
        }
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("workout_history_screen"),
        contentPadding =
            PaddingValues(
                start = Dimensions.screenHorizontal,
                end = Dimensions.screenHorizontal,
                bottom = Spacing.xxl,
            ),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item(key = "header") {
            ScreenHeader(
                title = stringResource(R.string.workout_history_screen_title),
                onBack = onBack,
            )
        }
        item(key = "calendar") {
            WorkoutHistoryCalendar(
                state = state,
                cells = cells,
                weekdayOrder = weekdayOrder,
                locale = locale,
                onPrevMonth = onPrevMonth,
                onNextMonth = onNextMonth,
                onSelectDate = onSelectDate,
            )
        }
        val selectedDate = state.selectedDate
        when {
            state.totalCount == 0 -> {
                item(key = "empty") {
                    Text(
                        text = stringResource(R.string.workout_history_screen_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp).testTag("workout_history_screen_empty"),
                    )
                }
            }

            selectedDate == null -> {
                item(key = "no_day") {
                    Text(
                        text = stringResource(R.string.workout_history_no_day),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp).testTag("workout_history_no_day"),
                    )
                }
            }

            else -> {
                item(key = "day_title") {
                    Text(
                        text = formatLongDate(selectedDate, locale),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                    )
                }
                items(items = state.selectedSessions, key = { it.id }) { item ->
                    HistoryCard(
                        item = item,
                        distanceUnit = distanceUnit,
                        onClick = { onOpenSession(item.id) },
                    )
                }
            }
        }
    }
}

@Suppress("LongMethod")
@Composable
private fun WorkoutHistoryCalendar(
    state: WorkoutHistoryUi,
    cells: List<MonthCell>,
    weekdayOrder: List<DayOfWeek>,
    locale: Locale,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
) {
    SectionCard(modifier = Modifier.testTag("workout_history_calendar")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onPrevMonth,
                modifier = Modifier.testTag("workout_history_prev"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.workout_history_prev_month),
                )
            }
            Text(
                text = formatMonthYear(state.month, locale),
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).testTag("workout_history_month"),
            )
            IconButton(
                onClick = onNextMonth,
                enabled = state.canGoNextMonth,
                modifier = Modifier.testTag("workout_history_next"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = stringResource(R.string.workout_history_next_month),
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            weekdayOrder.forEach { day ->
                Text(
                    text = formatWeekdayShort(day, locale),
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(Spacing.xs))
        cells.chunked(DAYS_IN_WEEK).forEach { week ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                week.forEach { cell ->
                    CalendarDayCell(
                        cell = cell,
                        locale = locale,
                        selected = cell.date != null && cell.date == state.selectedDate,
                        onSelectDate = onSelectDate,
                    )
                }
            }
        }
    }
}

@Suppress("LongMethod", "CyclomaticComplexMethod")
@Composable
private fun RowScope.CalendarDayCell(
    cell: MonthCell,
    locale: Locale,
    selected: Boolean,
    onSelectDate: (LocalDate) -> Unit,
) {
    val date = cell.date
    if (date == null) {
        Spacer(Modifier.weight(1f).height(Dimensions.touchTarget))
        return
    }
    val hasWorkout = cell.count > 0
    val description =
        if (hasWorkout) {
            pluralStringResource(
                R.plurals.workout_history_day_a11y,
                cell.count,
                formatDate(date, locale),
                formatInt(cell.count, locale),
            )
        } else {
            formatDate(date, locale)
        }
    val shape = RoundedCornerShape(10.dp)
    val background =
        when {
            selected -> MaterialTheme.colorScheme.primary
            hasWorkout -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        }
    val contentColor =
        when {
            selected -> MaterialTheme.colorScheme.onPrimary
            hasWorkout -> MaterialTheme.colorScheme.onSurface
            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
        }
    val dotColor =
        if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.primary
        }
    Box(
        modifier =
            Modifier
                .weight(1f)
                .height(Dimensions.touchTarget)
                .semantics(mergeDescendants = true) { contentDescription = description }
                .then(
                    if (hasWorkout) {
                        Modifier.clickable(role = Role.Button) { onSelectDate(date) }
                    } else {
                        Modifier
                    },
                ).testTag("workout_history_day_$date"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(shape)
                    .background(background)
                    .then(
                        if (cell.isToday) {
                            Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                        } else {
                            Modifier
                        },
                    ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = formatInt(date.dayOfMonth, locale),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected || cell.isToday) FontWeight.Bold else FontWeight.Normal,
                color = contentColor,
            )
            if (hasWorkout) {
                Spacer(Modifier.height(2.dp))
                Box(
                    modifier =
                        Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                )
            }
        }
    }
}

private const val DAYS_IN_WEEK = 7
