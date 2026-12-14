package com.stopokhod.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.R
import com.stopokhod.app.ui.DayStat
import com.stopokhod.app.ui.StepsViewModel
import com.stopokhod.app.ui.components.ScreenHeader
import com.stopokhod.app.ui.components.SectionCard
import com.stopokhod.app.ui.components.StatTile
import com.stopokhod.app.ui.components.WeeklyChart
import com.stopokhod.app.ui.currentLocale
import com.stopokhod.app.ui.formatDate
import com.stopokhod.app.ui.formatInt

@Composable
fun ReportScreen(
    viewModel: StepsViewModel,
    onOpenSettings: () -> Unit,
) {
    val steps by viewModel.todaySteps.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val goal by viewModel.goal.collectAsStateWithLifecycle()

    val locale = currentLocale()
    val report = remember(history, steps) { viewModel.report(history, steps) }
    val monthMax = remember(report) { report.month.maxOfOrNull { it.steps }?.coerceAtLeast(1) ?: 1 }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
    ) {
        ScreenHeader(title = stringResource(R.string.report_title), onSettings = onOpenSettings)

        Spacer(Modifier.height(8.dp))

        SectionCard(title = stringResource(R.string.report_week_summary)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(
                    value = formatInt(report.weekTotal, locale),
                    label = stringResource(R.string.report_week_total),
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    value = formatInt(report.weekAverage, locale),
                    label = stringResource(R.string.report_week_average),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(
                    value = report.bestDay?.let { formatInt(it.steps, locale) } ?: stringResource(R.string.value_none),
                    label = stringResource(R.string.report_best_day),
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    value = report.bestDay?.let { formatDate(it.date, locale) } ?: stringResource(R.string.value_none),
                    label = stringResource(R.string.report_best_day_when),
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        SectionCard(title = stringResource(R.string.report_week_chart)) {
            WeeklyChart(data = report.week, goal = goal.steps)
        }

        Spacer(Modifier.height(16.dp))

        SectionCard(title = stringResource(R.string.report_last_30_days)) {
            report.month.reversed().forEach { day ->
                DayRow(day = day, maxSteps = monthMax, locale = locale)
            }
        }
    }
}

@Composable
private fun DayRow(
    day: DayStat,
    maxSteps: Int,
    locale: java.util.Locale,
) {
    val fraction = if (maxSteps > 0) (day.steps.toFloat() / maxSteps).coerceIn(0f, 1f) else 0f
    val barColor =
        if (day.isToday) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
        }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = formatDate(day.date, locale),
            modifier = Modifier.width(64.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
        )
        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            if (fraction > 0f) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth(fraction.coerceAtLeast(0.02f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(barColor),
                )
            }
        }
        Text(
            text = formatInt(day.steps, locale),
            modifier = Modifier.width(64.dp),
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
