package com.stopokhod.app.core.data

import com.stopokhod.app.core.data.local.FakeMetaDao
import com.stopokhod.app.core.data.local.FakeStepDayDao
import com.stopokhod.app.core.data.local.MetaKeys
import com.stopokhod.app.core.data.local.StepDayEntity
import com.stopokhod.app.core.model.Clock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class StepHistoryImporterTest {
    private val dao = FakeStepDayDao()
    private val metaDao = FakeMetaDao()
    private val today: LocalDate = LocalDate.of(2024, 5, 15)
    private val clock = FixedClock(today)
    private val legacy = FakeLegacySteps()
    private val importer =
        StepHistoryImporter(dao = dao, metaDao = metaDao, legacy = legacy, clock = clock)

    @Test
    fun `closed days and today's steps are imported`() =
        runTest {
            legacy.current =
                LegacySteps.Snapshot(
                    history = mapOf(today.minusDays(1) to 4_000, today.minusDays(2) to 1_000),
                    today = today,
                    todaySteps = 900,
                    lastRaw = 1_500f,
                )

            assertTrue(importer.importIfNeeded())

            assertEquals(4_000, dao.stored()[today.minusDays(1).toString()]?.steps)
            assertEquals(1_000, dao.stored()[today.minusDays(2).toString()]?.steps)
            assertEquals(900, dao.stored()[today.toString()]?.steps)
            assertEquals("1500.0", metaDao.stored()[MetaKeys.LAST_RAW])
            assertEquals(today.toString(), metaDao.stored()[MetaKeys.LAST_DAY])
        }

    @Test
    fun `the import runs only once`() =
        runTest {
            legacy.current =
                LegacySteps.Snapshot(
                    history = mapOf(today.minusDays(1) to 100),
                    today = today,
                    todaySteps = 5,
                    lastRaw = null,
                )
            assertTrue(importer.importIfNeeded())

            legacy.current =
                LegacySteps.Snapshot(
                    history = mapOf(today.minusDays(2) to 999),
                    today = today,
                    todaySteps = 999,
                    lastRaw = null,
                )

            assertEquals(false, importer.importIfNeeded())
            assertNull(dao.stored()[today.minusDays(2).toString()])
        }

    @Test
    fun `existing rows always win over imported ones`() =
        runTest {
            dao.upsert(StepDayEntity(today.toString(), steps = 777, updatedAtEpochMs = 0))
            legacy.current =
                LegacySteps.Snapshot(
                    history = emptyMap(),
                    today = today,
                    todaySteps = 1,
                    lastRaw = null,
                )

            importer.importIfNeeded()

            assertEquals(777, dao.stored()[today.toString()]?.steps)
        }

    @Test
    fun `a legacy day that is no longer today is not imported as today`() =
        runTest {
            legacy.current =
                LegacySteps.Snapshot(
                    history = mapOf(today.minusDays(1) to 4_000),
                    today = today.minusDays(1),
                    todaySteps = 4_000,
                    lastRaw = null,
                )

            importer.importIfNeeded()

            assertEquals(4_000, dao.stored()[today.minusDays(1).toString()]?.steps)
            assertNull(dao.stored()[today.toString()])
        }

    @Test
    fun `an empty legacy store only writes the marker`() =
        runTest {
            legacy.current = null

            assertTrue(importer.importIfNeeded())
            assertTrue(dao.stored().isEmpty())
            assertEquals(
                clock.now().toString(),
                metaDao.stored()[MetaKeys.LEGACY_IMPORTED_AT],
            )
        }

    private class FakeLegacySteps(
        var current: LegacySteps.Snapshot? = null,
    ) : LegacySteps {
        override fun snapshot(): LegacySteps.Snapshot? = current

        override fun clear() = Unit
    }

    private class FixedClock(
        private val date: LocalDate,
    ) : Clock {
        override fun today(): LocalDate = date

        override fun now(): Instant = date.atStartOfDay().toInstant(ZoneOffset.UTC)
    }
}
