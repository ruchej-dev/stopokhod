package com.stopokhod.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** CSV export format (docs/REFACTOR_PLAN.md R5.1): header, ordering, ISO dates, CRLF. */
class StepHistoryCsvTest {
    @Test
    fun `empty history is still a valid csv with a header`() {
        assertEquals(csv("date,steps"), StepHistoryCsv.format(emptyList()))
    }

    @Test
    fun `days are sorted chronologically and formatted with iso dates`() {
        val days =
            listOf(
                StepDay(LocalDate.of(2024, 5, 15), 300),
                StepDay(LocalDate.of(2024, 5, 13), 0),
                StepDay(LocalDate.of(2024, 5, 14), 120),
            )

        assertEquals(
            csv("date,steps", "2024-05-13,0", "2024-05-14,120", "2024-05-15,300"),
            StepHistoryCsv.format(days),
        )
    }

    @Test
    fun `a formatted csv parses back into the same days`() {
        val days =
            listOf(
                StepDay(LocalDate.of(2024, 5, 13), 0),
                StepDay(LocalDate.of(2024, 5, 14), 120),
                StepDay(LocalDate.of(2024, 5, 15), 300),
            )

        assertEquals(days, StepHistoryCsv.parse(StepHistoryCsv.format(days)).getOrThrow())
    }

    @Test
    fun `a parse accepts lf line endings, a bom and blank lines`() {
        val text = "\uFEFFdate,steps\n\n2024-05-14,120\n2024-05-13,0\n\n"

        val days = StepHistoryCsv.parse(text).getOrThrow()

        assertEquals(
            listOf(StepDay(LocalDate.of(2024, 5, 13), 0), StepDay(LocalDate.of(2024, 5, 14), 120)),
            days,
        )
    }

    @Test
    fun `a missing or wrong header is rejected`() {
        assertTrue(StepHistoryCsv.parse("").isFailure)
        assertTrue(StepHistoryCsv.parse("2024-05-13,120\r\n").isFailure)
        assertTrue(StepHistoryCsv.parse("day,count\r\n2024-05-13,120\r\n").isFailure)
    }

    @Test
    fun `a header without rows is rejected`() {
        assertTrue(StepHistoryCsv.parse("date,steps\r\n").isFailure)
    }

    @Test
    fun `malformed rows are rejected with their line number`() {
        val cases =
            listOf(
                "date,steps\r\n2024-05-13\r\n" to "Line 2",
                "date,steps\r\n2024-05-13,abc\r\n" to "Line 2",
                "date,steps\r\n13.05.2024,120\r\n" to "Line 2",
                "date,steps\r\n2024-05-13,-1\r\n" to "Line 2",
                "date,steps\r\n2024-05-13,1000001\r\n" to "Line 2",
                "date,steps\r\n2024-05-13,1\r\n2024-05-13,2\r\n" to "Line 3",
            )

        cases.forEach { (text, expected) ->
            val result = StepHistoryCsv.parse(text)
            assertTrue("Expected failure for $text", result.isFailure)
            val message = result.exceptionOrNull()?.message.orEmpty()
            assertTrue("Expected '$expected' in '$message'", message.contains(expected))
        }
    }

    private fun csv(vararg lines: String): String = lines.joinToString(separator = CRLF, postfix = CRLF)

    private companion object {
        const val CRLF = "\r\n"
    }
}
