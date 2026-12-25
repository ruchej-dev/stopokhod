package com.stopokhod.app.feature.workout

import androidx.compose.runtime.Immutable
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Smallest window the chart zooms into: five minutes of session time. */
const val MIN_CHART_WINDOW_MS = 5 * 60_000L

/** Visible time window of the workout chart, in fractions of the session duration. */
@Immutable
data class ChartWindow(
    val zoom: Float = MIN_ZOOM,
    val start: Float = 0f,
) {
    val width: Float get() = 1f / zoom
    val end: Float get() = start + width

    /** Changes the zoom keeping [focus] (or the window centre) at the same relative spot. */
    fun zoomTo(
        newZoom: Float,
        focus: Float? = null,
    ): ChartWindow {
        val clamped = newZoom.coerceAtLeast(MIN_ZOOM)
        val newWidth = 1f / clamped
        val anchor = (focus ?: (start + width / 2f)).coerceIn(start, end)
        val relative = ((anchor - start) / width).coerceIn(0f, 1f)
        return ChartWindow(clamped, (anchor - relative * newWidth).coerceIn(0f, 1f - newWidth))
    }

    /** Moves the window by [delta] as a fraction of the full session time. */
    fun panBy(delta: Float): ChartWindow = copy(start = (start + delta).coerceIn(0f, 1f - width))

    companion object {
        const val MIN_ZOOM = 1f
    }
}

/** Zoom factors doubling from 1× up to a window of at most [MIN_CHART_WINDOW_MS]. */
fun chartZoomLevels(durationMs: Long): List<Float> {
    if (durationMs <= MIN_CHART_WINDOW_MS) return listOf(ChartWindow.MIN_ZOOM)
    val maxZoom = durationMs.toFloat() / MIN_CHART_WINDOW_MS
    val levels = mutableListOf(ChartWindow.MIN_ZOOM)
    var zoom = 2f
    while (zoom < maxZoom) {
        levels += zoom
        zoom *= 2f
    }
    if (maxZoom > levels.last() * 1.02f) {
        levels += maxZoom
    } else {
        levels[levels.lastIndex] = maxZoom
    }
    return levels
}

/** Values of the chart at one point on the time axis, for the cursor readout. */
@Immutable
data class ChartReadoutUi(
    val fraction: Float,
    val elapsedMs: Long,
    val distanceMeters: Float,
    val speedKmh: Float,
    val cadenceSpm: Int,
    val distanceFraction: Float,
    val speedFraction: Float,
)

/** Linearly interpolates distance and speed at [fraction] of the session time. */
fun chartReadoutAt(
    chart: WorkoutChartUi,
    fraction: Float,
): ChartReadoutUi? {
    val points = chart.points
    if (points.size < 2 || chart.maxElapsedMs <= 0L) return null
    val x = fraction.coerceIn(0f, 1f)
    var index = 0
    while (index < points.size - 2 && points[index + 1].x < x) index++
    val a = points[index]
    val b = points[index + 1]
    val span = b.x - a.x
    val t = if (span > 0f) ((x - a.x) / span).coerceIn(0f, 1f) else 0f
    val distanceFraction = a.distanceFraction + (b.distanceFraction - a.distanceFraction) * t
    val speedFraction = a.speedFraction + (b.speedFraction - a.speedFraction) * t
    val clampedSpeed = speedFraction.coerceIn(0f, 1f)
    return ChartReadoutUi(
        fraction = x,
        elapsedMs = (x * chart.maxElapsedMs).roundToLong(),
        distanceMeters = distanceFraction.coerceIn(0f, 1f) * chart.maxDistanceMeters,
        speedKmh = clampedSpeed * chart.maxSpeedKmh,
        cadenceSpm = (clampedSpeed * chart.maxCadenceSpm).roundToInt(),
        distanceFraction = distanceFraction,
        speedFraction = speedFraction,
    )
}
