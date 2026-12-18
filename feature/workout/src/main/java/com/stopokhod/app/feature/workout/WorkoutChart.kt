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
import androidx.compose.foundation.layout.padding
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
import com.stopokhod.app.core.designsystem.formatDistance
import com.stopokhod.app.core.designsystem.formatDuration
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.designsystem.theme.Spacing
import com.stopokhod.app.core.designsystem.theme.extendedColors
import com.stopokhod.app.core.model.DistanceUnit
import java.util.Locale

/**
 * Distance and speed over the session time, drawn as two separate sparklines with their own scale
 * and legend. Keeping the series apart avoids the misleading crossing of independently normalized
 * curves (docs/UI_AUDIT.md §3.4).
 */
@Suppress("LongMethod")
@Composable
fun WorkoutChart(
    chart: WorkoutChartUi,
    modifier: Modifier = Modifier,
    speedUnit: SpeedUnit = SpeedUnit.KMH,
    distanceUnit: DistanceUnit = DistanceUnit.KM,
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
        val distanceText = formatDistance(chart.maxDistanceMeters, distanceUnit, locale)
        val speedText = speedValueText(chart = chart, speedUnit = speedUnit, locale = locale)
        val description = stringResource(R.string.workout_chart_a11y_summary, distanceText, speedText)
        val distanceColor = MaterialTheme.extendedColors.chartDistance
        val speedColor = MaterialTheme.extendedColors.chartSpeed
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .testTag("workout_chart")
                    .semantics(mergeDescendants = true) { contentDescription = description },
        ) {
            Sparkline(
                fractions = chart.points.map { it.distanceFraction },
                color = distanceColor,
                label = stringResource(R.string.workout_chart_legend_distance, distanceText),
                lapBoundaries = chart.lapBoundaries,
            )
            Spacer(Modifier.height(Spacing.md))
            Sparkline(
                fractions = chart.points.map { it.speedFraction },
                color = speedColor,
                label = speedLegendText(chart = chart, speedUnit = speedUnit, locale = locale),
                lapBoundaries = chart.lapBoundaries,
            )
            if (chart.maxElapsedMs > 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs).testTag("workout_chart_time_axis"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatDuration(0L),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = formatDuration(chart.maxElapsedMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                text = stringResource(R.string.workout_chart_distance_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.sm).testTag("workout_chart_hint"),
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
    stringResource(
        if (speedUnit == SpeedUnit.KMH) {
            R.string.workout_chart_legend_speed
        } else {
            R.string.workout_chart_legend_speed_spm
        },
        when (speedUnit) {
            SpeedUnit.KMH -> formatDecimal(chart.maxSpeedKmh, locale, decimals = 1)
            SpeedUnit.SPM -> formatInt(chart.maxCadenceSpm, locale)
        },
    )

@Composable
private fun speedValueText(
    chart: WorkoutChartUi,
    speedUnit: SpeedUnit,
    locale: Locale,
): String =
    when (speedUnit) {
        SpeedUnit.KMH -> {
            stringResource(R.string.workout_unit_kmh, formatDecimal(chart.maxSpeedKmh, locale, decimals = 1))
        }

        SpeedUnit.SPM -> {
            stringResource(R.string.workout_unit_spm, formatInt(chart.maxCadenceSpm, locale))
        }
    }

@Composable
private fun Sparkline(
    fractions: List<Float>,
    color: Color,
    label: String,
    lapBoundaries: List<Float> = emptyList(),
) {
    Column(Modifier.fillMaxWidth()) {
        ChartLegend(color = color, text = label)
        Spacer(Modifier.height(Spacing.xs))
        val gridColor = color.copy(alpha = GRID_ALPHA)
        val lapColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = LAP_MARKER_ALPHA)
        Box(modifier = Modifier.fillMaxWidth().height(SPARKLINE_HEIGHT)) {
            Canvas(Modifier.fillMaxSize()) {
                drawLine(
                    color = gridColor,
                    start = Offset(0f, size.height),
                    end = Offset(size.width, size.height),
                    strokeWidth = 1.dp.toPx(),
                )
                lapBoundaries.forEach { boundary ->
                    if (boundary > 0f && boundary < 1f) {
                        val x = boundary * size.width
                        drawLine(
                            color = lapColor,
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                }
                val path = Path()
                fractions.forEachIndexed { index, fraction ->
                    val x = if (fractions.size > 1) index.toFloat() / (fractions.size - 1) * size.width else 0f
                    val y = size.height - fraction.coerceIn(0f, 1f) * size.height
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
    }
}

@Composable
private fun ChartLegend(
    color: Color,
    text: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Start) {
        Box(
            modifier =
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(color),
        )
        Spacer(Modifier.width(Spacing.xs + Spacing.xxs))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private val SPARKLINE_HEIGHT = 96.dp
private const val GRID_ALPHA = 0.15f
private const val LAP_MARKER_ALPHA = 0.45f
private const val MIN_CHART_POINTS = 2
