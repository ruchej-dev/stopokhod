package com.stopokhod.app.feature.workout

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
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
 *
 * Tap or drag horizontally to read the values at a point; the −/+ buttons zoom the shared time
 * axis down to a five-minute window (at 1× dragging moves the cursor, zoomed dragging pans).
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
        val zoomLevels = remember(chart.maxElapsedMs) { chartZoomLevels(chart.maxElapsedMs) }
        var zoomIndex by rememberSaveable { mutableIntStateOf(0) }
        var windowStart by rememberSaveable { mutableFloatStateOf(0f) }
        var cursorFraction by rememberSaveable { mutableFloatStateOf(NO_CURSOR) }
        val safeZoomIndex = zoomIndex.coerceIn(0, zoomLevels.lastIndex)
        val window =
            ChartWindow(
                zoom = zoomLevels[safeZoomIndex],
                start = windowStart.coerceIn(0f, 1f - 1f / zoomLevels[safeZoomIndex]),
            )
        val readout = if (cursorFraction != NO_CURSOR) chartReadoutAt(chart, cursorFraction) else null
        val readoutText =
            readout?.let {
                readoutText(readout = it, speedUnit = speedUnit, distanceUnit = distanceUnit, locale = locale)
            }
        val chartDescription =
            if (readoutText != null) {
                stringResource(R.string.workout_chart_a11y_readout, description, readoutText)
            } else {
                description
            }
        val cursor = readout?.let { ChartCursorUi(it.fraction, it) }
        val changeZoom: (Int) -> Unit = { step ->
            val nextIndex = (safeZoomIndex + step).coerceIn(0, zoomLevels.lastIndex)
            if (nextIndex != safeZoomIndex) {
                val focus = cursorFraction.takeIf { it != NO_CURSOR }
                val next = window.zoomTo(zoomLevels[nextIndex], focus)
                zoomIndex = nextIndex
                windowStart = next.start
            }
        }
        val onTap: (Float) -> Unit = { axisFraction ->
            cursorFraction = (window.start + axisFraction * window.width).coerceIn(0f, 1f)
        }
        val onDragStart: (Float) -> Unit = { axisFraction ->
            if (safeZoomIndex == 0) {
                cursorFraction = (window.start + axisFraction * window.width).coerceIn(0f, 1f)
            }
        }
        val onDrag: (Float) -> Unit = { deltaFraction ->
            if (safeZoomIndex == 0) {
                val current = if (cursorFraction == NO_CURSOR) window.start else cursorFraction
                cursorFraction = (current + deltaFraction * window.width).coerceIn(0f, 1f)
            } else {
                windowStart = window.panBy(-deltaFraction * window.width).start
            }
        }
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .testTag("workout_chart")
                    .semantics(mergeDescendants = true) { contentDescription = chartDescription },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = readoutText.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    minLines = 1,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).testTag("workout_chart_readout"),
                )
                ChartZoomButton(
                    iconRes = R.drawable.ic_map_zoom_out,
                    label = stringResource(R.string.workout_chart_zoom_out),
                    enabled = safeZoomIndex > 0,
                    testTag = "workout_chart_zoom_out",
                    onClick = { changeZoom(-1) },
                )
                ChartZoomButton(
                    iconRes = R.drawable.ic_map_zoom_in,
                    label = stringResource(R.string.workout_chart_zoom_in),
                    enabled = safeZoomIndex < zoomLevels.lastIndex,
                    testTag = "workout_chart_zoom_in",
                    onClick = { changeZoom(1) },
                )
            }
            Sparkline(
                points = chart.points,
                series = Series.DISTANCE,
                color = distanceColor,
                label = stringResource(R.string.workout_chart_legend_distance, distanceText),
                lapBoundaries = chart.lapBoundaries,
                window = window,
                cursor = cursor,
                chartTestTag = "workout_chart_distance",
                onTap = onTap,
                onDragStart = onDragStart,
                onDrag = onDrag,
            )
            Spacer(Modifier.height(Spacing.md))
            Sparkline(
                points = chart.points,
                series = Series.SPEED,
                color = speedColor,
                label = speedLegendText(chart = chart, speedUnit = speedUnit, locale = locale),
                lapBoundaries = chart.lapBoundaries,
                window = window,
                cursor = cursor,
                chartTestTag = "workout_chart_speed",
                onTap = onTap,
                onDragStart = onDragStart,
                onDrag = onDrag,
            )
            if (chart.maxElapsedMs > 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs).testTag("workout_chart_time_axis"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatDuration((window.start * chart.maxElapsedMs).toLong()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = formatDuration((window.end * chart.maxElapsedMs).toLong()),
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
private fun readoutText(
    readout: ChartReadoutUi,
    speedUnit: SpeedUnit,
    distanceUnit: DistanceUnit,
    locale: Locale,
): String {
    val time = formatDuration(readout.elapsedMs)
    val distance = formatDistance(readout.distanceMeters, distanceUnit, locale)
    val speed =
        when (speedUnit) {
            SpeedUnit.KMH -> {
                stringResource(R.string.workout_unit_kmh, formatDecimal(readout.speedKmh, locale, decimals = 1))
            }

            SpeedUnit.SPM -> {
                stringResource(R.string.workout_unit_spm, formatInt(readout.cadenceSpm, locale))
            }
        }
    return stringResource(R.string.workout_chart_readout, time, distance, speed)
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
private fun ChartZoomButton(
    @DrawableRes iconRes: Int,
    label: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .minimumInteractiveComponentSize()
                .size(ZOOM_BUTTON_SIZE)
                .testTag(testTag)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint =
                if (enabled) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = DISABLED_ALPHA)
                },
            modifier = Modifier.size(ZOOM_ICON_SIZE),
        )
    }
}

private enum class Series {
    DISTANCE,
    SPEED,
    ;

    fun value(point: ChartPointUi): Float =
        when (this) {
            DISTANCE -> point.distanceFraction
            SPEED -> point.speedFraction
        }

    fun value(readout: ChartReadoutUi): Float =
        when (this) {
            DISTANCE -> readout.distanceFraction
            SPEED -> readout.speedFraction
        }
}

private data class ChartCursorUi(
    val fraction: Float,
    val readout: ChartReadoutUi,
)

@Composable
private fun Sparkline(
    points: List<ChartPointUi>,
    series: Series,
    color: Color,
    label: String,
    lapBoundaries: List<Float>,
    window: ChartWindow,
    cursor: ChartCursorUi?,
    chartTestTag: String,
    onTap: (Float) -> Unit,
    onDragStart: (Float) -> Unit,
    onDrag: (Float) -> Unit,
) {
    val tapState = rememberUpdatedState(onTap)
    val dragStartState = rememberUpdatedState(onDragStart)
    val dragState = rememberUpdatedState(onDrag)
    val gridColor = color.copy(alpha = GRID_ALPHA)
    val lapColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = LAP_MARKER_ALPHA)
    val cursorColor = MaterialTheme.colorScheme.onSurface.copy(alpha = CURSOR_ALPHA)
    Column(Modifier.fillMaxWidth()) {
        ChartLegend(color = color, text = label)
        Spacer(Modifier.height(Spacing.xs))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(SPARKLINE_HEIGHT)
                .testTag(chartTestTag)
                .sparklineGestures(tapState, dragStartState, dragState),
        ) {
            drawSparkline(
                points = points,
                series = series,
                window = window,
                color = color,
                gridColor = gridColor,
                lapColor = lapColor,
                cursorColor = cursorColor,
                lapBoundaries = lapBoundaries,
                cursor = cursor,
            )
        }
    }
}

private fun Modifier.sparklineGestures(
    onTap: State<(Float) -> Unit>,
    onDragStart: State<(Float) -> Unit>,
    onDrag: State<(Float) -> Unit>,
): Modifier =
    pointerInput(Unit) {
        detectTapGestures { offset ->
            val width = size.width.toFloat()
            if (width > 0f) onTap.value((offset.x / width).coerceIn(0f, 1f))
        }
    }.pointerInput(Unit) {
        detectHorizontalDragGestures(
            onDragStart = { offset ->
                val width = size.width.toFloat()
                if (width > 0f) onDragStart.value((offset.x / width).coerceIn(0f, 1f))
            },
            onHorizontalDrag = { change, dragAmount ->
                change.consume()
                val width = size.width.toFloat()
                if (width > 0f) onDrag.value(dragAmount / width)
            },
        )
    }

private fun DrawScope.drawSparkline(
    points: List<ChartPointUi>,
    series: Series,
    window: ChartWindow,
    color: Color,
    gridColor: Color,
    lapColor: Color,
    cursorColor: Color,
    lapBoundaries: List<Float>,
    cursor: ChartCursorUi?,
) {
    drawLine(
        color = gridColor,
        start = Offset(0f, size.height),
        end = Offset(size.width, size.height),
        strokeWidth = 1.dp.toPx(),
    )
    clipRect {
        fun xOf(fraction: Float): Float = (fraction - window.start) / window.width * size.width

        lapBoundaries.forEach { boundary ->
            if (boundary > window.start && boundary < window.end) {
                val x = xOf(boundary)
                drawLine(
                    color = lapColor,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1.dp.toPx(),
                )
            }
        }
        val path = Path()
        points.forEachIndexed { index, point ->
            val x = xOf(point.x)
            val y = size.height - series.value(point).coerceIn(0f, 1f) * size.height
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        if (cursor != null) {
            val x = xOf(cursor.fraction)
            val y = size.height - series.value(cursor.readout).coerceIn(0f, 1f) * size.height
            drawLine(
                color = cursorColor,
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = 1.dp.toPx(),
            )
            drawCircle(color = color, radius = CURSOR_RADIUS.toPx(), center = Offset(x, y))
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
private val ZOOM_BUTTON_SIZE = 32.dp
private val ZOOM_ICON_SIZE = 18.dp
private val CURSOR_RADIUS = 3.dp
private const val NO_CURSOR = -1f
private const val GRID_ALPHA = 0.15f
private const val LAP_MARKER_ALPHA = 0.45f
private const val CURSOR_ALPHA = 0.6f
private const val DISABLED_ALPHA = 0.38f
private const val MIN_CHART_POINTS = 2
