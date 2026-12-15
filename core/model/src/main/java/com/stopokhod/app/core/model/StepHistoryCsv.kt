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
    fun parse(text: String): Result<List<StepDay>> =
        parseDays(text).map { days -> days.map { StepDay(it.key, it.value) }.sortedBy { it.date } }

    private fun parseDays(text: String): Result<Map<LocalDate, Int>> {
        val lines =
            text
                .removePrefix("\uFEFF")
                .lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toList()
        val header = lines.firstOrNull()
        if (header == null || !header.equals(HEADER, ignoreCase = true)) {
            return Result.failure(
                IllegalArgumentException("Expected the header '$HEADER', got '${header ?: "nothing"}'"),
            )
        }
        val days = LinkedHashMap<LocalDate, Int>()
        for ((index, line) in lines.drop(1).withIndex()) {
            val row =
                parseRow(line, lineNumber = index + 2, seen = days.keys)
                    .getOrElse { return Result.failure(it) }
            days[row.first] = row.second
        }
        if (days.isEmpty()) return Result.failure(IllegalArgumentException("The CSV file has no days"))
        return Result.success(days)
    }

    private fun parseRow(
        line: String,
        lineNumber: Int,
        seen: Set<LocalDate>,
    ): Result<Pair<LocalDate, Int>> {
        val parts = line.split(',')
        val dateRaw = parts.firstOrNull()?.trim().orEmpty()
        return try {
            require(parts.size == 2) { "Line $lineNumber: expected 'date,steps'" }
            val date = LocalDate.parse(dateRaw)
            val steps =
                parts[1].trim().toIntOrNull()
                    ?: throw IllegalArgumentException("Line $lineNumber: steps must be a number")
            require(steps in 0..StepDay.MAX_STEPS_PER_DAY) { "Line $lineNumber: steps out of range: $steps" }
            require(date !in seen) { "Line $lineNumber: duplicate date $date" }
            Result.success(date to steps)
        } catch (e: DateTimeParseException) {
            Result.failure(IllegalArgumentException("Line $lineNumber: invalid ISO date '$dateRaw'", e))
        } catch (e: IllegalArgumentException) {
            Result.failure(e)
        }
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
