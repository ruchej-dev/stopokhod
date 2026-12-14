package com.stopokhod.app.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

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

fun formatDate(
    date: LocalDate,
    locale: Locale,
): String = date.format(DateTimeFormatter.ofPattern("d MMM", locale))

fun formatWeekdayShort(
    date: LocalDate,
    locale: Locale,
): String =
    date.dayOfWeek
        .getDisplayName(TextStyle.SHORT, locale)
        .trim()
        .take(2)
