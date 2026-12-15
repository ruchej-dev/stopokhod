package com.stopokhod.app.core.model

import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * Formats the step history as a plain CSV file (docs/REFACTOR_PLAN.md R5.1).
 *
 * The format is deliberately locale-independent: ISO-8601 dates, no localized decimal separators
 * and RFC 4180 line endings, so the file opens in any spreadsheet regardless of the app language.
 */
object StepHistoryCsv {
    private const val HEADER = "date,steps"
    private const val LINE_SEPARATOR = "\r\n"

    /**
     * Parses a CSV produced by [format] back into days (docs/REFACTOR_PLAN.md R6.7).
     *
     * Strict on purpose: the header is required, every line must be `date,steps`, dates must be
     * ISO-8601 and unique, and the step count must fit `0..StepDay.MAX_STEPS_PER_DAY`. Returns a
     * failure with a human-readable reason instead of silently dropping broken rows.
     */
    fun parse(text: String): Result<List<StepDay>> {
        val lines =
            text.removePrefix("\uFEFF")
                .lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toList()
        if (lines.isEmpty()) return Result.failure(IllegalArgumentException("The CSV file is empty"))
        if (!lines.first().equals(HEADER, ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Expected the header '$HEADER', got '${lines.first()}'"))
        }
        val days = LinkedHashMap<LocalDate, Int>()
        for (index in 1 until lines.size) {
            val lineNumber = index + 1
            val parts = lines[index].split(',')
            if (parts.size != 2) {
                return Result.failure(IllegalArgumentException("Line $lineNumber: expected 'date,steps'"))
            }
            val date =
                try {
                    LocalDate.parse(parts[0].trim())
                } catch (e: DateTimeParseException) {
                    return Result.failure(
                        IllegalArgumentException("Line $lineNumber: invalid ISO date '${parts[0].trim()}'", e),
                    )
                }
            val steps =
                parts[1].trim().toIntOrNull()
                    ?: return Result.failure(IllegalArgumentException("Line $lineNumber: steps must be a number"))
            if (steps !in 0..StepDay.MAX_STEPS_PER_DAY) {
                return Result.failure(IllegalArgumentException("Line $lineNumber: steps out of range: $steps"))
            }
            if (days.containsKey(date)) {
                return Result.failure(IllegalArgumentException("Line $lineNumber: duplicate date $date"))
            }
            days[date] = steps
        }
        if (days.isEmpty()) return Result.failure(IllegalArgumentException("The CSV file has no days"))
        return Result.success(days.map { StepDay(it.key, it.value) }.sortedBy { it.date })
    }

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
