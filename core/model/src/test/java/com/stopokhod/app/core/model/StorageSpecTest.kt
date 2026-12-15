package com.stopokhod.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class StorageSpecTest {
    @Test
    fun `year and month ranges are inclusive calendar bounds`() {
        val year = StorageSpec.yearRange(2024)
        assertEquals(LocalDate.of(2024, 1, 1), year.from)
        assertEquals(LocalDate.of(2024, 12, 31), year.toInclusive)
        assertTrue(year.contains(LocalDate.of(2024, 6, 15)))

        val month = StorageSpec.monthRange(YearMonth.of(2024, 2))
        assertEquals(LocalDate.of(2024, 2, 1), month.from)
        assertEquals(LocalDate.of(2024, 2, 29), month.toInclusive)
        assertFalse(month.contains(LocalDate.of(2024, 3, 1)))
    }

    @Test
    fun `older than N years ends the day before the anniversary`() {
        val today = LocalDate.of(2025, 5, 15)
        val range = StorageSpec.olderThan(today, 3)!!

        assertEquals(LocalDate.of(StorageSpec.MIN_YEAR, 1, 1), range.from)
        assertEquals(LocalDate.of(2022, 5, 14), range.toInclusive)
        assertTrue(range.contains(LocalDate.of(2022, 5, 14)))
        assertFalse(range.contains(LocalDate.of(2022, 5, 15)))
    }

    @Test
    fun `older than a century is empty and returns null`() {
        assertNull(StorageSpec.olderThan(LocalDate.of(2025, 5, 15), 200))
    }

    @Test
    fun `archive is suggested for old history large workout count or large database`() {
        val today = LocalDate.of(2025, 5, 15)
        assertTrue(
            StorageSpec.suggestsArchive(
                today,
                StorageSummary(oldestWorkout = LocalDate.of(2021, 1, 1)),
            ),
        )
        assertTrue(
            StorageSpec.suggestsArchive(
                today,
                StorageSummary(workoutCount = StorageSpec.RECOMMENDED_WORKOUT_COUNT),
            ),
        )
        assertTrue(
            StorageSpec.suggestsArchive(
                today,
                StorageSummary(databaseBytes = StorageSpec.RECOMMENDED_DATABASE_BYTES),
            ),
        )
        assertFalse(
            StorageSpec.suggestsArchive(
                today,
                StorageSummary(
                    oldestWorkout = LocalDate.of(2023, 1, 1),
                    workoutCount = 10,
                    databaseBytes = 1024,
                ),
            ),
        )
    }

    @Test
    fun `blank and overlong workout names are normalized`() {
        assertNull(WorkoutSessionSpec.normalizeName("   "))
        assertEquals("Morning loop", WorkoutSessionSpec.normalizeName("  Morning loop  "))
        assertEquals(
            WorkoutSessionSpec.NAME_MAX_LENGTH,
            WorkoutSessionSpec.normalizeName("x".repeat(100))!!.length,
        )
    }
}
