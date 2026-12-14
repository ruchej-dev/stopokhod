package com.stopokhod.app.core.model

import org.junit.Assert.assertEquals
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

    private fun csv(vararg lines: String): String = lines.joinToString(separator = CRLF, postfix = CRLF)

    private companion object {
        const val CRLF = "\r\n"
    }
}
