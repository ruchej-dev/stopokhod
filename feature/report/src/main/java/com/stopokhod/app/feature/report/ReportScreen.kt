package com.stopokhod.app.feature.report

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.components.StatTile
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatDate
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.designsystem.formatWeekdayShort
import com.stopokhod.app.core.designsystem.theme.Dimensions
import com.stopokhod.app.core.designsystem.theme.Spacing
import com.stopokhod.app.core.model.StepDay
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale
import com.stopokhod.app.core.designsystem.R as DesignR

@Composable
fun ReportRoute(
    onOpenToday: () -> Unit,
    viewModel: ReportViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ReportScreen(
        state = state,
        onOpenToday = onOpenToday,
        onSelectDay = viewModel::selectDay,
        onDismissDay = viewModel::clearSelection,
        onSetDaySteps = viewModel::setSelectedDaySteps,
        onShowEmptyDaysChange = viewModel::setShowEmptyDays,
    )
}

@Composable
fun ReportScreen(
    state: ReportUiState,
    onOpenToday: () -> Unit = {},
    onSelectDay: (LocalDate) -> Unit = {},
    onDismissDay: () -> Unit = {},
    onSetDaySteps: (Int) -> Unit = {},
    onShowEmptyDaysChange: (Boolean) -> Unit = {},
) {
    val locale = currentLocale()

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("report_list"),
        contentPadding =
            PaddingValues(
                start = Dimensions.screenHorizontal,
                end = Dimensions.screenHorizontal,
                bottom = Spacing.xxl,
            ),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        reportItems(
            state = state,
            locale = locale,
            onOpenToday = onOpenToday,
            onSelectDay = onSelectDay,
            onShowEmptyDaysChange = onShowEmptyDaysChange,
        )
    }

    state.selectedDay?.let { detail ->
        DayDetailSheet(
            detail = detail,
            locale = locale,
            saveFailed = state.selectedDaySaveFailed,
            onSaveSteps = onSetDaySteps,
            onDismiss = onDismissDay,
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.reportItems(
    state: ReportUiState,
    locale: Locale,
    onOpenToday: () -> Unit,
    onSelectDay: (LocalDate) -> Unit,
    onShowEmptyDaysChange: (Boolean) -> Unit,
) {
    item(key = "header") {
        ScreenHeader(
            title = stringResource(R.string.report_title),
        )
    }
    if (state.isEmpty) {
        item(key = "empty") { EmptyReportCard(onOpenToday = onOpenToday) }
        return
    }
    item(key = "summary") { WeekSummaryCard(state = state, locale = locale) }
    item(key = "chart") {
        SectionCard(title = stringResource(R.string.report_week_chart)) {
            WeeklyChart(data = state.week, goalFraction = state.goalFraction, onDayClick = onSelectDay)
        }
    }
    item(key = "month_title") {
        Text(
            text = stringResource(R.string.report_last_30_days),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(start = Spacing.xs, top = Spacing.xs),
        )
    }
    if (state.calendar.isNotEmpty()) {
        item(key = "calendar") {
            MonthCalendarCard(
                cells = state.calendar,
                weekdayOrder = state.weekdayOrder,
                locale = locale,
                onSelectDay = onSelectDay,
            )
        }
    }
    if (state.topDays.isNotEmpty()) {
        item(key = "top_days") { TopDaysCard(topDays = state.topDays, locale = locale) }
    }
    item(key = "days_header") {
        DayListHeader(
            showEmptyDays = state.showEmptyDays,
            onShowEmptyDaysChange = onShowEmptyDaysChange,
        )
    }
    items(items = state.visibleMonth, key = { it.date }) { day ->
        DayRow(day = day, locale = locale, onClick = onSelectDay)
    }
}

@Composable
private fun DayListHeader(
    showEmptyDays: Boolean,
    onShowEmptyDaysChange: (Boolean) -> Unit,
) {
    Column(modifier = Modifier.padding(top = Spacing.xs)) {
        Text(
            text = stringResource(R.string.report_days_title),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(start = Spacing.xs),
        )
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimensions.touchTarget)
                    .toggleable(
                        value = showEmptyDays,
                        role = Role.Checkbox,
                        onValueChange = onShowEmptyDaysChange,
                    ).testTag("report_show_empty_days"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = showEmptyDays, onCheckedChange = null)
            Spacer(Modifier.width(Spacing.sm))
            Text(
                text = stringResource(R.string.report_show_empty_days),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun EmptyReportCard(onOpenToday: () -> Unit) {
    SectionCard(
        title = stringResource(R.string.report_empty_title),
        modifier = Modifier.testTag("report_empty"),
    ) {
        Text(
            text = stringResource(R.string.report_empty_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.md))
        Button(
            onClick = onOpenToday,
            modifier = Modifier.fillMaxWidth().heightIn(min = Dimensions.touchTarget).testTag("report_open_today"),
        ) {
            Text(stringResource(R.string.report_open_today))
        }
    }
}

@Composable
private fun WeekSummaryCard(
    state: ReportUiState,
    locale: Locale,
) {
    SectionCard(title = stringResource(R.string.report_week_summary)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            StatTile(
                value = formatInt(state.weekTotal, locale),
                label = stringResource(R.string.report_week_total),
                modifier = Modifier.weight(1f),
            )
            StatTile(
                value = formatInt(state.weekAverage, locale),
                label = stringResource(R.string.report_week_average),
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(Spacing.md))
        val bestDay = state.bestDay
        StatTile(
            value =
                bestDay?.let { formatInt(it.steps, locale) }
                    ?: stringResource(DesignR.string.value_none),
            label =
                bestDay?.let {
                    stringResource(R.string.report_best_day_detail, formatDate(it.date, locale))
                } ?: stringResource(R.string.report_best_day),
            modifier = Modifier.fillMaxWidth().testTag("report_best_day"),
        )
    }
}

@Composable
private fun DayRow(
    day: ReportBar,
    locale: Locale,
    onClick: (LocalDate) -> Unit = {},
) {
    val openDayLabel = stringResource(R.string.report_open_day)
    val rowDescription =
        pluralStringResource(
            R.plurals.report_day_a11y,
            day.steps,
            formatDate(day.date, locale),
            formatInt(day.steps, locale),
        )

    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag("report_day_${day.date}")
                .semantics(mergeDescendants = true) { contentDescription = rowDescription }
                .clickable(role = Role.Button, onClickLabel = openDayLabel) { onClick(day.date) },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatDate(day.date, locale),
                modifier = Modifier.weight(0.30f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
            )
            DayBar(day = day)
            Text(
                text = formatInt(day.steps, locale),
                modifier = Modifier.weight(0.26f),
                textAlign = TextAlign.End,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun RowScope.DayBar(day: ReportBar) {
    val barColor =
        if (day.isToday) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
        }
    Box(
        modifier =
            Modifier
                .weight(1f)
                .padding(horizontal = Spacing.sm)
                .height(Spacing.sm)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        if (day.fraction > 0f) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(day.fraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(barColor),
            )
        }
    }
}

@Composable
private fun TopDaysCard(
    topDays: List<TopDay>,
    locale: Locale,
) {
    SectionCard(
        title = stringResource(R.string.report_top_days_title),
        modifier = Modifier.testTag("report_top_days"),
    ) {
        topDays.forEachIndexed { index, day ->
            if (index > 0) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = Spacing.xxs),
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
            }
            TopDayRow(day = day, locale = locale)
        }
    }
}

@Composable
private fun TopDayRow(
    day: TopDay,
    locale: Locale,
) {
    val placeLabel = stringResource(placeRes(day.place))
    val kcalText = stringResource(DesignR.string.unit_kcal, formatInt(day.caloriesKcal, locale))
    val rowDescription =
        pluralStringResource(
            R.plurals.report_top_day_a11y,
            day.steps,
            placeLabel,
            formatDate(day.date, locale),
            formatInt(day.steps, locale),
            kcalText,
        )

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag("report_top_day_${day.place}")
                .semantics(mergeDescendants = true) { contentDescription = rowDescription }
                .padding(vertical = Spacing.xs + Spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(medalRes(day.place)),
            contentDescription = null,
            modifier = Modifier.size(40.dp),
        )
        Spacer(Modifier.width(Spacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = formatDate(day.date, locale),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = formatInt(day.steps, locale),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(Spacing.sm))
        TopDayCalories(day = day, locale = locale)
    }
}

@Composable
private fun TopDayCalories(
    day: TopDay,
    locale: Locale,
) {
    Row {
        Text(
            text = formatInt(day.caloriesKcal, locale),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.alignByBaseline(),
        )
        Spacer(Modifier.width(Spacing.xs))
        Text(
            text = stringResource(R.string.report_kcal_unit),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.alignByBaseline(),
        )
    }
}

private fun placeRes(place: Int): Int =
    when (place) {
        1 -> R.string.report_top_place_1
        2 -> R.string.report_top_place_2
        else -> R.string.report_top_place_3
    }

private fun medalRes(place: Int): Int =
    when (place) {
        1 -> R.drawable.ic_medal_gold
        2 -> R.drawable.ic_medal_silver
        else -> R.drawable.ic_medal_bronze
    }

@Composable
private fun MonthCalendarCard(
    cells: List<CalendarCell>,
    weekdayOrder: List<DayOfWeek>,
    locale: Locale,
    onSelectDay: (LocalDate) -> Unit = {},
) {
    val order = if (weekdayOrder.isEmpty()) DayOfWeek.entries else weekdayOrder
    SectionCard(modifier = Modifier.testTag("report_month_calendar")) {
        Row(modifier = Modifier.fillMaxWidth()) {
            order.forEach { day ->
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
        Spacer(Modifier.height(Spacing.sm))
        cells.chunked(DAYS_IN_CALENDAR_ROW).forEach { week ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                week.forEach { cell -> CalendarDayCell(cell = cell, locale = locale, onSelectDay = onSelectDay) }
            }
        }
        Spacer(Modifier.height(Spacing.xs))
        CalendarLegend()
    }
}

@Composable
private fun RowScope.CalendarDayCell(
    cell: CalendarCell,
    locale: Locale,
    onSelectDay: (LocalDate) -> Unit = {},
) {
    val date = cell.date
    if (date == null) {
        Spacer(Modifier.weight(1f).height(Dimensions.touchTarget))
        return
    }
    val description =
        pluralStringResource(
            R.plurals.report_calendar_day_a11y,
            cell.steps,
            formatDate(date, locale),
            formatInt(cell.steps, locale),
            cell.percent,
        )
    val openDayLabel = stringResource(R.string.report_open_day)
    Box(
        modifier =
            Modifier
                .weight(1f)
                .height(Dimensions.touchTarget)
                .testTag("report_calendar_day_$date")
                .semantics(mergeDescendants = true) { contentDescription = description }
                .clickable(role = Role.Button, onClickLabel = openDayLabel) { onSelectDay(date) },
        contentAlignment = Alignment.Center,
    ) {
        CalendarDayPlate(cell = cell, locale = locale)
    }
}

@Composable
private fun CalendarDayPlate(
    cell: CalendarCell,
    locale: Locale,
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(Dimensions.calendarPlateHeight)
                .clip(shape)
                .background(heatColor(cell.level))
                .then(
                    if (cell.isToday) {
                        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                    } else {
                        Modifier
                    },
                ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = formatInt(cell.dayOfMonth, locale),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (cell.isToday) FontWeight.Bold else FontWeight.Normal,
                color =
                    if (cell.level == HeatLevel.GOAL) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
            )
            if (cell.level == HeatLevel.GOAL) {
                Spacer(Modifier.height(Spacing.xxs))
                Box(
                    modifier =
                        Modifier
                            .size(3.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onPrimary),
                )
            }
        }
    }
}

@Composable
private fun CalendarLegend() {
    val items =
        listOf(
            HeatLevel.NONE to R.string.report_calendar_legend_none,
            HeatLevel.LOW to R.string.report_calendar_legend_low,
            HeatLevel.MID to R.string.report_calendar_legend_mid,
            HeatLevel.GOAL to R.string.report_calendar_legend_goal,
        )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs + Spacing.xxs),
    ) {
        items.forEach { (level, labelRes) ->
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(12.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(heatColor(level)),
                )
                Spacer(Modifier.height(Spacing.xxs))
                Text(
                    text = stringResource(labelRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun heatColor(level: HeatLevel): Color =
    when (level) {
        HeatLevel.NONE -> MaterialTheme.colorScheme.surfaceVariant
        HeatLevel.LOW -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        HeatLevel.MID -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        HeatLevel.GOAL -> MaterialTheme.colorScheme.primary
    }

private const val DAYS_IN_CALENDAR_ROW = 7
