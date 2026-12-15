package com.stopokhod.app.feature.report

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.core.designsystem.components.InfoRow
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.components.StatTile
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatDate
import com.stopokhod.app.core.designsystem.formatDecimal
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.designsystem.formatWeekdayShort
import com.stopokhod.app.core.model.StepDay
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale
import com.stopokhod.app.core.designsystem.R as DesignR

@Composable
fun ReportRoute(
    onOpenInfo: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDebug: () -> Unit = {},
    viewModel: ReportViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ReportScreen(
        state = state,
        onOpenInfo = onOpenInfo,
        onOpenSettings = onOpenSettings,
        onOpenDebug = onOpenDebug,
        onSelectDay = viewModel::selectDay,
        onDismissDay = viewModel::clearSelection,
        onSetDaySteps = viewModel::setSelectedDaySteps,
        onShowEmptyDaysChange = viewModel::setShowEmptyDays,
    )
}

@Composable
fun ReportScreen(
    state: ReportUiState,
    onOpenInfo: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenDebug: () -> Unit = {},
    onSelectDay: (LocalDate) -> Unit = {},
    onDismissDay: () -> Unit = {},
    onSetDaySteps: (Int) -> Unit = {},
    onShowEmptyDaysChange: (Boolean) -> Unit = {},
) {
    val locale = currentLocale()

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("report_list"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            ScreenHeader(
                title = stringResource(R.string.report_title),
                onInfo = onOpenInfo,
                onInfoLongClick = onOpenDebug,
                onSettings = onOpenSettings,
            )
        }
        if (state.isEmpty) {
            item(key = "empty") { EmptyReportCard() }
        }
        item(key = "summary") {
            WeekSummaryCard(state = state, locale = locale)
        }
        item(key = "chart") {
            SectionCard(title = stringResource(R.string.report_week_chart)) {
                WeeklyChart(data = state.week, onDayClick = onSelectDay)
            }
        }
        item(key = "month_title") {
            Column(modifier = Modifier.padding(top = 4.dp)) {
                Text(
                    text = stringResource(R.string.report_last_30_days),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(start = 4.dp),
                )
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .toggleable(
                                value = state.showEmptyDays,
                                role = Role.Checkbox,
                                onValueChange = onShowEmptyDaysChange,
                            ).testTag("report_show_empty_days"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = state.showEmptyDays, onCheckedChange = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.report_show_empty_days),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        if (!state.isEmpty && state.calendar.isNotEmpty()) {
            item(key = "calendar") {
                MonthCalendarCard(
                    cells = state.calendar,
                    locale = locale,
                    onSelectDay = onSelectDay,
                )
            }
        }
        if (state.topDays.isNotEmpty()) {
            item(key = "top_days") { TopDaysCard(topDays = state.topDays, locale = locale) }
        }
        items(items = state.visibleMonth, key = { it.date }) { day ->
            DayRow(day = day, locale = locale, onClick = onSelectDay)
        }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayDetailSheet(
    detail: DayDetail,
    locale: Locale,
    saveFailed: Boolean,
    onSaveSteps: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        DayDetailContent(
            detail = detail,
            locale = locale,
            saveFailed = saveFailed,
            onSaveSteps = onSaveSteps,
            onClose = onDismiss,
        )
    }
}

@Composable
private fun DayDetailContent(
    detail: DayDetail,
    locale: Locale,
    saveFailed: Boolean,
    onSaveSteps: (Int) -> Unit,
    onClose: () -> Unit,
) {
    var editing by rememberSaveable(detail.date) { mutableStateOf(false) }
    var input by rememberSaveable(detail.date) { mutableStateOf("") }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag("report_day_sheet")
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
    ) {
        Text(
            text = formatDate(detail.date, locale),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag("report_day_sheet_title"),
        )
        Spacer(Modifier.height(8.dp))
        InfoRow(
            title = stringResource(R.string.report_day_steps),
            value =
                pluralStringResource(
                    DesignR.plurals.steps_count,
                    detail.steps,
                    formatInt(detail.steps, locale),
                ),
            modifier = Modifier.testTag("report_day_sheet_steps"),
        )
        InfoRow(
            title = stringResource(R.string.report_day_distance),
            value = stringResource(DesignR.string.unit_km, formatDecimal(detail.distanceKm, locale)),
            modifier = Modifier.testTag("report_day_sheet_distance"),
        )
        InfoRow(
            title = stringResource(R.string.report_day_calories),
            value = stringResource(DesignR.string.unit_kcal, formatInt(detail.caloriesKcal, locale)),
            modifier = Modifier.testTag("report_day_sheet_calories"),
        )
        InfoRow(
            title = stringResource(R.string.report_day_goal),
            value =
                stringResource(
                    R.string.report_day_goal_value,
                    detail.percent,
                    formatInt(detail.goalSteps, locale),
                ),
            modifier = Modifier.testTag("report_day_sheet_goal"),
        )
        if (saveFailed) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.report_day_save_error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("report_day_save_error"),
            )
        }
        Spacer(Modifier.height(12.dp))
        if (editing) {
            DayStepsEditor(
                input = input,
                onInputChange = { input = it },
                locale = locale,
                onCancel = { editing = false },
                onConfirm = { steps ->
                    editing = false
                    onSaveSteps(steps)
                },
            )
        } else {
            OutlinedButton(
                onClick = {
                    input = detail.steps.toString()
                    editing = true
                },
                modifier = Modifier.fillMaxWidth().testTag("report_day_edit"),
            ) {
                Text(stringResource(R.string.report_day_edit))
            }
        }
        Spacer(Modifier.height(8.dp))
        TextButton(
            onClick = onClose,
            modifier = Modifier.fillMaxWidth().testTag("report_day_close"),
        ) {
            Text(stringResource(DesignR.string.action_close))
        }
    }
}

@Composable
private fun EmptyReportCard() {
    SectionCard(
        title = stringResource(R.string.report_empty_title),
        modifier = Modifier.testTag("report_empty"),
    ) {
        Text(
            text = stringResource(R.string.report_empty_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun WeekSummaryCard(
    state: ReportUiState,
    locale: Locale,
) {
    SectionCard(title = stringResource(R.string.report_week_summary)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(
                value =
                    state.bestDay?.let { formatInt(it.steps, locale) }
                        ?: stringResource(DesignR.string.value_none),
                label = stringResource(R.string.report_best_day),
                modifier = Modifier.weight(1f),
            )
            StatTile(
                value =
                    state.bestDay?.let { formatDate(it.date, locale) }
                        ?: stringResource(DesignR.string.value_none),
                label = stringResource(R.string.report_best_day_when),
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(12.dp))
        StatTile(
            value =
                state.averageCadenceSpm?.let { cadence ->
                    stringResource(R.string.report_speed_value, formatInt(cadence, locale))
                } ?: stringResource(DesignR.string.value_none),
            label = stringResource(R.string.report_average_speed),
            modifier = Modifier.fillMaxWidth().testTag("report_average_speed"),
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
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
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
                .padding(horizontal = 8.dp)
                .height(8.dp)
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
                    modifier = Modifier.padding(vertical = 2.dp),
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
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
                .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(medalRes(day.place)),
            contentDescription = null,
            modifier = Modifier.size(40.dp),
        )
        Spacer(Modifier.width(12.dp))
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
        Spacer(Modifier.width(8.dp))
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
        Spacer(Modifier.width(4.dp))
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
    locale: Locale,
    onSelectDay: (LocalDate) -> Unit = {},
) {
    SectionCard(modifier = Modifier.testTag("report_month_calendar")) {
        Row(modifier = Modifier.fillMaxWidth()) {
            DayOfWeek.entries.forEach { day ->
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
        Spacer(Modifier.height(8.dp))
        cells.chunked(DAYS_IN_CALENDAR_ROW).forEach { week ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                week.forEach { cell -> CalendarDayCell(cell = cell, locale = locale, onSelectDay = onSelectDay) }
            }
            Spacer(Modifier.height(4.dp))
        }
        Spacer(Modifier.height(4.dp))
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
        Spacer(Modifier.weight(1f).height(CALENDAR_CELL_HEIGHT))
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
    val shape = RoundedCornerShape(8.dp)
    val modifier =
        Modifier
            .weight(1f)
            .height(CALENDAR_CELL_HEIGHT)
            .clip(shape)
            .background(heatColor(cell.level))
            .then(
                if (cell.isToday) {
                    Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                } else {
                    Modifier
                },
            ).testTag("report_calendar_day_$date")
            .semantics(mergeDescendants = true) { contentDescription = description }
            .clickable(role = Role.Button, onClickLabel = openDayLabel) { onSelectDay(date) }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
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
        horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                Spacer(Modifier.height(2.dp))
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

@Composable
private fun DayStepsEditor(
    input: String,
    onInputChange: (String) -> Unit,
    locale: Locale,
    onCancel: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val parsed = input.toIntOrNull()
    val error =
        when {
            input.isEmpty() -> {
                stringResource(R.string.report_day_edit_error_empty)
            }

            parsed == null || parsed > StepDay.MAX_STEPS_PER_DAY -> {
                stringResource(
                    R.string.report_day_edit_error_range,
                    formatInt(StepDay.MAX_STEPS_PER_DAY, locale),
                )
            }

            else -> {
                null
            }
        }
    Text(
        text = stringResource(R.string.report_day_edit_title),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(4.dp))
    OutlinedTextField(
        value = input,
        onValueChange = { value -> onInputChange(value.filter(Char::isDigit).take(MAX_STEP_INPUT_DIGITS)) },
        label = { Text(stringResource(R.string.report_day_edit_input_label)) },
        singleLine = true,
        isError = error != null,
        supportingText =
            error?.let { message ->
                {
                    Text(
                        text = message,
                        modifier = Modifier.testTag("report_day_edit_error"),
                    )
                }
            },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().testTag("report_day_edit_input"),
    )
    Spacer(Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        TextButton(onClick = onCancel, modifier = Modifier.testTag("report_day_edit_cancel")) {
            Text(stringResource(DesignR.string.action_cancel))
        }
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = {
                val steps = parsed?.takeIf { it in 0..StepDay.MAX_STEPS_PER_DAY }
                if (steps != null) onConfirm(steps)
            },
            enabled = error == null,
            modifier = Modifier.testTag("report_day_edit_save"),
        ) {
            Text(stringResource(DesignR.string.action_save))
        }
    }
}

private const val MAX_STEP_INPUT_DIGITS = 7
private const val DAYS_IN_CALENDAR_ROW = 7
private val CALENDAR_CELL_HEIGHT = 34.dp
