package com.stopokhod.app.feature.workout

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatDecimal
import com.stopokhod.app.core.designsystem.formatInt
import java.util.Locale

/**
 * Distance and speed curves over the session time.
 *
 * Both series are scaled to 0..1 in [WorkoutChartUi]; this composable only draws paths and legends
 * (docs/AGENTS.md §4 rule 3).
 */
@Composable
fun WorkoutChart(
    chart: WorkoutChartUi,
    modifier: Modifier = Modifier,
    speedUnit: SpeedUnit = SpeedUnit.KMH,
) {
    val locale = currentLocale()
    Column(modifier = modifier.fillMaxWidth()) {
        if (chart.points.size < MIN_CHART_POINTS) {
            Text(
                text = stringResource(R.string.workout_chart_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("workout_chart_empty"),
            )
            return@Column
        }
        val description = stringResource(R.string.workout_chart_a11y)
        val distanceColor = MaterialTheme.colorScheme.primary
        val speedColor = MaterialTheme.colorScheme.secondary
        ChartCanvas(chart = chart, description = description)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ChartLegend(
                color = distanceColor,
                text =
                    stringResource(
                        R.string.workout_chart_legend_distance,
                        formatDecimal(chart.maxDistanceKm, locale),
                    ),
            )
            ChartLegend(
                color = speedColor,
                text = speedLegendText(chart = chart, speedUnit = speedUnit, locale = locale),
            )
        }
    }
}

@Composable
private fun speedLegendText(
    chart: WorkoutChartUi,
    speedUnit: SpeedUnit,
    locale: Locale,
): String =
    when (speedUnit) {
        SpeedUnit.KMH -> {
            stringResource(
                R.string.workout_chart_legend_speed,
                formatDecimal(chart.maxSpeedKmh, locale, decimals = 1),
            )
        }

        SpeedUnit.SPM -> {
            stringResource(
                R.string.workout_chart_legend_speed_spm,
                formatInt(chart.maxCadenceSpm, locale),
            )
        }
    }

@Composable
private fun ChartCanvas(
    chart: WorkoutChartUi,
    description: String,
) {
    val distanceColor = MaterialTheme.colorScheme.primary
    val speedColor = MaterialTheme.colorScheme.secondary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(160.dp)
                .testTag("workout_chart")
                .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val strokeWidth = 2.dp.toPx()
            drawLine(
                color = gridColor,
                start = Offset(0f, size.height),
                end = Offset(size.width, size.height),
                strokeWidth = 1.dp.toPx(),
            )
            val distancePath = Path()
            val speedPath = Path()
            chart.points.forEachIndexed { index, point ->
                val x = point.x * size.width
                val distanceY = size.height - point.distanceFraction * size.height
                val speedY = size.height - point.speedFraction * size.height
                if (index == 0) {
                    distancePath.moveTo(x, distanceY)
                    speedPath.moveTo(x, speedY)
                } else {
                    distancePath.lineTo(x, distanceY)
                    speedPath.lineTo(x, speedY)
                }
            }
            val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawPath(speedPath, speedColor, style = stroke)
            drawPath(distancePath, distanceColor, style = stroke)
        }
    }
}

@Composable
private fun ChartLegend(
    color: Color,
    text: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier =
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(color),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val MIN_CHART_POINTS = 2
