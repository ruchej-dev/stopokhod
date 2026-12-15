package com.stopokhod.app.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.stopokhod.app.core.model.DistanceUnit
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Locale-aware, thread-safe formatting helpers.
 *
 * `NumberFormat` instances are not thread-safe, so they are created per call instead of being
 * shared in a global (docs/AUDIT.md O5). Dates are formatted with the app's current locale.
 */
@Composable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

fun formatInt(
    value: Int,
    locale: Locale,
): String = NumberFormat.getIntegerInstance(locale).format(value)

fun formatDecimal(
    value: Float,
    locale: Locale,
    decimals: Int = 2,
): String = String.format(locale, "%.${decimals}f", value)

/** Formats a distance with its unit: km with 2 decimals, meters as whole locale-grouped numbers. */
@Composable
fun formatDistance(
    meters: Float,
    unit: DistanceUnit,
    locale: Locale,
): String =
    when (unit) {
        DistanceUnit.KM -> {
            stringResource(R.string.unit_km, formatDecimal(meters / METERS_PER_KM, locale))
        }

        DistanceUnit.METERS -> {
            stringResource(R.string.unit_m, formatInt(meters.roundToInt(), locale))
        }
    }

/** Formats an active duration as `mm:ss` or `h:mm:ss` (no locale-dependent digits in a timer). */
fun formatDuration(millis: Long): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun formatDate(
    date: LocalDate,
    locale: Locale,
): String = date.format(DateTimeFormatter.ofPattern("d MMM", locale))

/** Full date without time, used as the selected-day heading in the workout history. */
fun formatLongDate(
    date: LocalDate,
    locale: Locale,
): String = date.format(DateTimeFormatter.ofPattern("d MMMM yyyy", locale))

/** Month and year heading of the workout history calendar. */
fun formatMonthYear(
    month: YearMonth,
    locale: Locale,
): String = month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale))

/** Locale-aware short date and time for session lists and details. */
fun formatShortDateTime(
    epochMs: Long,
    locale: Locale,
    zoneId: ZoneId = ZoneId.systemDefault(),
): String =
    DateTimeFormatter
        .ofPattern("d MMM yyyy, HH:mm", locale)
        .withZone(zoneId)
        .format(Instant.ofEpochMilli(epochMs))

/** Locale-aware time of day without seconds, used in compact debug event rows. */
fun formatTimeOfDay(
    epochMs: Long,
    locale: Locale,
    zoneId: ZoneId = ZoneId.systemDefault(),
): String =
    DateTimeFormatter
        .ofLocalizedTime(FormatStyle.MEDIUM)
        .withLocale(locale)
        .withZone(zoneId)
        .format(Instant.ofEpochMilli(epochMs))

/** Locale-aware date and time for timestamps such as crash reports. */
fun formatTimestamp(
    instant: Instant,
    locale: Locale,
    zoneId: ZoneId = ZoneId.systemDefault(),
): String =
    DateTimeFormatter
        .ofLocalizedDateTime(FormatStyle.MEDIUM)
        .withLocale(locale)
        .withZone(zoneId)
        .format(instant)

fun formatWeekdayShort(
    date: LocalDate,
    locale: Locale,
): String = formatWeekdayShort(date.dayOfWeek, locale)

fun formatWeekdayShort(
    dayOfWeek: DayOfWeek,
    locale: Locale,
): String =
    dayOfWeek
        .getDisplayName(TextStyle.SHORT, locale)
        .trim()
        .take(2)

private const val METERS_PER_KM = 1000f
