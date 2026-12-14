package com.stopokhod.app.ui

import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Приложение полностью на русском, поэтому и форматирование русское. */
val RU_LOCALE: Locale = Locale.forLanguageTag("ru")

private val integerFormat: NumberFormat = NumberFormat.getIntegerInstance(RU_LOCALE)
private val dayMonthFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", RU_LOCALE)

fun formatInt(value: Int): String = integerFormat.format(value)

fun formatDecimal(
    value: Float,
    decimals: Int = 2,
): String = String.format(RU_LOCALE, "%.${decimals}f", value)

fun formatDate(date: LocalDate): String = date.format(dayMonthFormatter)

fun formatWeekdayShort(date: LocalDate): String =
    date.dayOfWeek
        .getDisplayName(TextStyle.SHORT, RU_LOCALE)
        .trim()
        .take(2)
