package com.stopokhod.app.core.model

/**
 * Formats the step history as a plain CSV file (docs/REFACTOR_PLAN.md R5.1).
 *
 * The format is deliberately locale-independent: ISO-8601 dates, no localized decimal separators
 * and RFC 4180 line endings, so the file opens in any spreadsheet regardless of the app language.
 */
object StepHistoryCsv {
    private const val HEADER = "date,steps"
    private const val LINE_SEPARATOR = "\r\n"

    /** Returns the CSV text for [days], sorted chronologically, with a trailing line ending. */
    fun format(days: List<StepDay>): String =
        buildString {
            append(HEADER)
            days.sortedBy { it.date }.forEach { day ->
                append(LINE_SEPARATOR)
                append(day.date)
                append(',')
                append(day.steps)
            }
            append(LINE_SEPARATOR)
        }
}
