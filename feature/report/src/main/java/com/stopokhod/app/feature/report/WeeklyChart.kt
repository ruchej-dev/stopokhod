package com.stopokhod.app.feature.report

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatDate
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.designsystem.formatWeekdayShort
import com.stopokhod.app.core.designsystem.theme.Spacing
import java.time.LocalDate

@Composable
fun WeeklyChart(
    data: List<ReportBar>,
    goalFraction: Float = 0f,
    modifier: Modifier = Modifier,
    onDayClick: (LocalDate) -> Unit = {},
) {
    val locale = currentLocale()
    val chartDescription = stringResource(R.string.report_week_chart_a11y)
    val openDayLabel = stringResource(R.string.report_open_day)
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val goalColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .height(CHART_HEIGHT)
                .testTag("report_week_chart")
                .semantics { contentDescription = chartDescription },
    ) {
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 1.dp.toPx()
                if (data.size > 1) {
                    for (index in 1 until data.size) {
                        val x = size.width * index / data.size
                        drawLine(
                            color = gridColor,
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = stroke,
                        )
                    }
                }
                if (goalFraction > 0f) {
                    val y = size.height * (1f - goalFraction.coerceIn(0f, 1f))
                    drawLine(
                        color = goalColor.copy(alpha = 0.6f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.5.dp.toPx(),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                data.forEach { day ->
                    val fraction = day.fraction
                    val dayDescription =
                        pluralStringResource(
                            R.plurals.report_day_a11y,
                            day.steps,
                            formatDate(day.date, locale),
                            formatInt(day.steps, locale),
                        )
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("report_week_day_${day.date}")
                                .semantics { contentDescription = dayDescription }
                                .clickable(role = Role.Button, onClickLabel = openDayLabel) {
                                    onDayClick(day.date)
                                },
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        if (fraction > 0f) {
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxWidth(0.55f)
                                        .fillMaxHeight(fraction)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (day.isToday) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.32f)
                                            },
                                        ),
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(Spacing.xs + Spacing.xxs))
        Row(modifier = Modifier.fillMaxWidth()) {
            if (data.isNotEmpty()) {
                data.forEach { day ->
                    Text(
                        text = formatWeekdayShort(day.date, locale),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
                        color =
                            if (day.isToday) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f).padding(top = Spacing.xxs),
                    )
                }
            }
        }
    }
}

private val CHART_HEIGHT = 150.dp
