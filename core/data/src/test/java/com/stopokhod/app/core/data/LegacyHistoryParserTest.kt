package com.stopokhod.app.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LegacyHistoryParserTest {
    @Test
    fun `packed history is parsed into days`() {
        val parsed = LegacyHistoryParser.parse("2024-05-01:1000;2024-05-02:2500")

        assertEquals(
            mapOf(
                LocalDate.of(2024, 5, 1) to 1_000,
                LocalDate.of(2024, 5, 2) to 2_500,
            ),
            parsed,
        )
    }

    @Test
    fun `empty and blank input produce an empty history`() {
        assertTrue(LegacyHistoryParser.parse(null).isEmpty())
        assertTrue(LegacyHistoryParser.parse("").isEmpty())
        assertTrue(LegacyHistoryParser.parse("   ").isEmpty())
    }

    @Test
    fun `malformed entries are skipped without losing the valid ones`() {
        val parsed =
            LegacyHistoryParser.parse(
                listOf(
                    "2024-05-01:1000",
                    "garbage",
                    "2024-05-02",
                    "2024-05-03:abc",
                    "2024-05-04:-5",
                    "not-a-date:10",
                    "2024-05-05:700",
                ).joinToString(";"),
            )

        assertEquals(
            mapOf(
                LocalDate.of(2024, 5, 1) to 1_000,
                LocalDate.of(2024, 5, 5) to 700,
            ),
            parsed,
        )
    }

    @Test
    fun `a duplicate day keeps the last value`() {
        val parsed = LegacyHistoryParser.parse("2024-05-01:1000;2024-05-01:1200")

        assertEquals(mapOf(LocalDate.of(2024, 5, 1) to 1_200), parsed)
    }
}
