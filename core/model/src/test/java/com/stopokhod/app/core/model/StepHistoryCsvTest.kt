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
        val text = BOM + "date,steps" + LF + LF + "2024-05-14,120" + LF + "2024-05-13,0" + LF + LF

        val days = StepHistoryCsv.parse(text).getOrThrow()

        assertEquals(
            listOf(StepDay(LocalDate.of(2024, 5, 13), 0), StepDay(LocalDate.of(2024, 5, 14), 120)),
            days,
        )
    }

    @Test
    fun `a missing or wrong header is rejected`() {
        assertTrue(StepHistoryCsv.parse("").isFailure)
        assertTrue(StepHistoryCsv.parse(csv("2024-05-13,120")).isFailure)
        assertTrue(StepHistoryCsv.parse(csv("day,count", "2024-05-13,120")).isFailure)
    }

    @Test
    fun `a header without rows is rejected`() {
        assertTrue(StepHistoryCsv.parse(csv("date,steps")).isFailure)
    }

    @Test
    fun `malformed rows are rejected with their line number`() {
        val cases =
            listOf(
                csv("date,steps", "2024-05-13") to "Line 2",
                csv("date,steps", "2024-05-13,abc") to "Line 2",
                csv("date,steps", "13.05.2024,120") to "Line 2",
                csv("date,steps", "2024-05-13,-1") to "Line 2",
                csv("date,steps", "2024-05-13,1000001") to "Line 2",
                csv("date,steps", "2024-05-13,1", "2024-05-13,2") to "Line 3",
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
        const val LF = "\n"
        const val BOM = "\uFEFF"
    }
}
