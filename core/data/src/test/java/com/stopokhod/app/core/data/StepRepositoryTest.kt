package com.stopokhod.app.core.data

import app.cash.turbine.test
import com.stopokhod.app.core.data.local.FakeMetaDao
import com.stopokhod.app.core.data.local.FakeStepDayDao
import com.stopokhod.app.core.data.local.MetaEntity
import com.stopokhod.app.core.data.local.MetaKeys
import com.stopokhod.app.core.data.local.StepDayEntity
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.StepDay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class StepRepositoryTest {
    private val dao = FakeStepDayDao()
    private val metaDao = FakeMetaDao()
    private val clock = FakeClock()
    private var monotonicMs = 0L

    /**
     * The repository owns long-lived coroutines, so tests give it a scope on the test scheduler
     * instead of a child of the test coroutine (which [advanceUntilIdle] cannot drive).
     */
    private fun TestScope.repository(legacy: LegacySteps? = null) =
        RoomStepRepository(
            dao = dao,
            metaDao = metaDao,
            clock = clock,
            scope = CoroutineScope(StandardTestDispatcher(testScheduler)),
            legacy = legacy,
            elapsedRealtime = {
                monotonicMs += 30_000L
                monotonicMs
            },
        )

    @Test
    fun `added steps are visible immediately and persisted`() =
        runTest {
            val repository = repository()
            repository.initialize()
            advanceUntilIdle()

            assertEquals(120, repository.addSteps(120))
            assertEquals(120, repository.today.value.steps)
            advanceUntilIdle()

            assertEquals(120, dao.stored()[TODAY.toString()]?.steps)
            assertEquals(TODAY.toString(), metaDao.stored()[MetaKeys.LAST_DAY])
        }

    @Test
    fun `raw counter only adds the delta`() =
        runTest {
            val repository = repository()
            repository.initialize()
            advanceUntilIdle()

            assertEquals(0, repository.onRawCounter(1_000f))
            assertEquals(42, repository.onRawCounter(1_042f))
            advanceUntilIdle()

            assertEquals(42, dao.stored()[TODAY.toString()]?.steps)
        }

    @Test
    fun `day rollover closes the previous day and fills skipped days with zeros`() =
        runTest {
            val repository = repository()
            repository.initialize()
            repository.addSteps(300)
            advanceUntilIdle()

            clock.date = TODAY.plusDays(2)
            repository.syncDay()
            advanceUntilIdle()

            assertEquals(300, dao.stored()[TODAY.toString()]?.steps)
            assertEquals(0, dao.stored()[TODAY.plusDays(1).toString()]?.steps)
            assertEquals(0, dao.stored()[TODAY.plusDays(2).toString()]?.steps)
            assertEquals(0, repository.today.value.steps)
        }

    @Test
    fun `manual correction replaces today's count and persists it`() =
        runTest {
            val repository = repository()
            repository.initialize()
            repository.addSteps(100)
            advanceUntilIdle()

            repository.setTodaySteps(250)
            advanceUntilIdle()

            assertEquals(250, repository.today.value.steps)
            assertEquals(250, dao.stored()[TODAY.toString()]?.steps)
        }

    @Test
    fun `manual correction clamps negative and oversized values`() =
        runTest {
            val repository = repository()
            repository.initialize()
            advanceUntilIdle()

            repository.setTodaySteps(-5)
            assertEquals(0, repository.today.value.steps)

            repository.setTodaySteps(StepDay.MAX_STEPS_PER_DAY + 1)
            assertEquals(StepDay.MAX_STEPS_PER_DAY, repository.today.value.steps)
        }

    @Test
    fun `manual correction keeps the raw counter baseline`() =
        runTest {
            val repository = repository()
            repository.initialize()
            advanceUntilIdle()

            repository.onRawCounter(1_000f)
            repository.onRawCounter(1_042f)
            repository.setTodaySteps(500)

            assertEquals(508, repository.onRawCounter(1_050f))
            assertEquals(508, repository.today.value.steps)
        }

    @Test
    fun `manual correction after midnight does not overwrite yesterday`() =
        runTest {
            val repository = repository()
            repository.initialize()
            repository.addSteps(300)
            advanceUntilIdle()

            clock.date = TODAY.plusDays(1)
            repository.setTodaySteps(500)
            advanceUntilIdle()

            assertEquals(300, dao.stored()[TODAY.toString()]?.steps)
            assertEquals(500, dao.stored()[TODAY.plusDays(1).toString()]?.steps)
            assertEquals(500, repository.today.value.steps)
        }

    @Test
    fun `restart restores today's persisted steps`() =
        runTest {
            repository().apply {
                initialize()
                advanceUntilIdle()
                addSteps(500)
            }
            advanceUntilIdle()

            val restarted = repository()
            restarted.initialize()
            advanceUntilIdle()

            assertEquals(500, restarted.today.value.steps)
        }

    @Test
    fun `restart never lowers steps counted before the database read`() =
        runTest {
            repository().apply {
                initialize()
                advanceUntilIdle()
                addSteps(500)
            }
            advanceUntilIdle()

            val restarted = repository()
            restarted.addSteps(7)
            restarted.initialize()
            advanceUntilIdle()

            assertEquals(500, restarted.today.value.steps)
        }

    @Test
    fun `restart recovers the raw counter baseline`() =
        runTest {
            repository().apply {
                initialize()
                advanceUntilIdle()
                onRawCounter(1_000f)
                onRawCounter(1_100f)
            }
            advanceUntilIdle()
            assertEquals("1100.0", metaDao.stored()[MetaKeys.LAST_RAW])

            val restarted = repository()
            restarted.initialize()
            advanceUntilIdle()

            // The counter kept running while the process was dead: the gap is recovered.
            assertEquals(150, restarted.onRawCounter(1_150f))
        }

    @Test
    fun `restart persists and restores the raw counter timestamp`() =
        runTest {
            repository().apply {
                initialize()
                advanceUntilIdle()
                onRawCounter(1_000f)
                advanceUntilIdle()
            }
            val saved = metaDao.stored()[MetaKeys.LAST_RAW_ELAPSED]
            assertNotNull(saved)

            val restarted = repository()
            restarted.initialize()
            advanceUntilIdle()
            assertEquals(42, restarted.onRawCounter(1_042f))
        }

    @Test
    fun `days without data are filled on start`() =
        runTest {
            metaDao.put(MetaEntity(MetaKeys.LAST_DAY, TODAY.minusDays(3).toString()))
            clock.date = TODAY

            repository().also {
                it.initialize()
            }
            advanceUntilIdle()

            assertEquals(0, dao.stored()[TODAY.minusDays(2).toString()]?.steps)
            assertEquals(0, dao.stored()[TODAY.minusDays(1).toString()]?.steps)
        }

    @Test
    fun `history older than the retention window is trimmed`() =
        runTest {
            dao.upsert(StepDayEntity(date = "2020-01-01", steps = 10, updatedAtEpochMs = 0))

            repository().initialize()
            advanceUntilIdle()

            assertEquals(listOf(TODAY.minusDays(365).toString()), dao.trimRequests)
            assertTrue(dao.stored().keys.none { it == "2020-01-01" })
        }

    @Test
    fun `history flow emits persisted days with real dates`() =
        runTest {
            val repository = repository()
            repository.initialize()
            repository.addSteps(250)
            advanceUntilIdle()

            repository.history.test {
                var history = awaitItem()
                if (history.isEmpty()) history = awaitItem()
                assertEquals(listOf(StepDay(TODAY, 250)), history)
            }
        }

    @Test
    fun `repeated flushes never double the steps`() =
        runTest {
            val repository = repository()
            repository.initialize()
            advanceUntilIdle()
            val writesAfterStart = dao.writes

            repository.addSteps(120)
            advanceUntilIdle()
            repository.addSteps(30)
            advanceUntilIdle()

            assertEquals(150, dao.stored()[TODAY.toString()]?.steps)
            assertEquals(150, repository.today.value.steps)
            // One write per changed value: an idle writer does not touch the row again.
            assertEquals(writesAfterStart + 2, dao.writes)
        }

    @Test
    fun `conflated flushes persist the latest total`() =
        runTest {
            val repository = repository()
            repository.initialize()
            advanceUntilIdle()

            // Five updates in a row, one conflated write signal: no step may be lost.
            repeat(5) { repository.addSteps(10) }
            advanceUntilIdle()

            assertEquals(50, dao.stored()[TODAY.toString()]?.steps)
            assertEquals(50, repository.today.value.steps)
        }

    @Test
    fun `a failed write is retried without losing steps`() =
        runTest {
            val repository = repository()
            repository.initialize()
            advanceUntilIdle()

            dao.failuresRemaining = 1
            repository.addSteps(120)
            advanceUntilIdle()
            // The failed write leaves the previously stored snapshot in place.
            assertEquals(0, dao.stored()[TODAY.toString()]?.steps)

            repository.addSteps(5)
            advanceUntilIdle()

            // The retry writes the whole snapshot once, so the failed write cannot double anything.
            assertEquals(125, dao.stored()[TODAY.toString()]?.steps)
            assertEquals(125, repository.today.value.steps)
        }

    @Test
    fun `a failed rollover write keeps the closed day`() =
        runTest {
            val repository = repository()
            repository.initialize()
            repository.addSteps(300)

            clock.date = TODAY.plusDays(1)
            dao.failuresRemaining = 1
            repository.syncDay()
            advanceUntilIdle()

            repository.addSteps(7)
            advanceUntilIdle()

            assertEquals(300, dao.stored()[TODAY.toString()]?.steps)
            assertEquals(7, dao.stored()[TODAY.plusDays(1).toString()]?.steps)
        }

    @Test
    fun `legacy history is imported once and never overrides newer rows`() =
        runTest {
            dao.upsert(StepDayEntity(date = TODAY.toString(), steps = 900, updatedAtEpochMs = 0))
            val legacy =
                FakeLegacySteps(
                    LegacySteps.Snapshot(
                        history = mapOf(TODAY.minusDays(1) to 400),
                        today = TODAY,
                        todaySteps = 111,
                        lastRaw = 1_234f,
                    ),
                )

            val repository = repository(legacy)
            repository.initialize()
            advanceUntilIdle()
            assertEquals(400, dao.stored()[TODAY.minusDays(1).toString()]?.steps)
            assertEquals(900, dao.stored()[TODAY.toString()]?.steps)
            assertEquals(900, repository.today.value.steps)

            // A second import attempt must be a no-op even if the legacy store changed.
            legacy.current =
                LegacySteps.Snapshot(
                    history = mapOf(TODAY.minusDays(2) to 1),
                    today = TODAY,
                    todaySteps = 1,
                    lastRaw = 1f,
                )
            repository(legacy).apply {
                initialize()
            }
            advanceUntilIdle()

            assertEquals(null, dao.stored()[TODAY.minusDays(2).toString()])
            assertNotNull(metaDao.stored()[MetaKeys.LEGACY_IMPORTED_AT])
        }

    @Test
    fun `deleteAll wipes persisted history and resets the live counter`() =
        runTest {
            val repository = repository()
            repository.initialize()
            advanceUntilIdle()
            repository.addSteps(300)
            advanceUntilIdle()

            clock.date = TODAY.plusDays(1)
            repository.syncDay()
            advanceUntilIdle()
            repository.addSteps(50)
            advanceUntilIdle()
            assertEquals(2, dao.stored().size)

            val result = repository.deleteAll()
            advanceUntilIdle()

            assertTrue(result.isSuccess)
            assertEquals(0, repository.today.value.steps)
            assertEquals(TODAY.plusDays(1), repository.today.value.date)
            assertTrue(dao.stored().isEmpty())
            assertTrue(metaDao.stored().isEmpty())

            // The first step after deletion is counted from zero, not from the deleted baseline.
            repository.addSteps(10)
            advanceUntilIdle()
            assertEquals(10, dao.stored()[TODAY.plusDays(1).toString()]?.steps)
            assertEquals(1, dao.stored().size)
        }

    @Test
    fun `a pending write signal cannot resurrect deleted data`() =
        runTest {
            val repository = repository()
            repository.initialize()
            advanceUntilIdle()
            repository.addSteps(300)
            advanceUntilIdle()

            // Queue another update before the delete: the conflated signal is still pending.
            repository.addSteps(1)
            val result = repository.deleteAll()
            advanceUntilIdle()

            assertTrue(result.isSuccess)
            assertTrue(dao.stored().isEmpty())
            assertEquals(0, repository.today.value.steps)
        }

    private class FakeClock(
        var date: LocalDate = TODAY,
    ) : Clock {
        override fun today(): LocalDate = date

        override fun now(): Instant = date.atStartOfDay().toInstant(ZoneOffset.UTC)
    }

    private class FakeLegacySteps(
        var current: LegacySteps.Snapshot?,
    ) : LegacySteps {
        override fun snapshot(): LegacySteps.Snapshot? = current

        override fun clear() = Unit
    }

    private companion object {
        val TODAY: LocalDate = LocalDate.of(2024, 5, 15)
    }

    @Test
    fun `a past day can be corrected without touching today`() =
        runTest {
            val repository = repository()
            repository.initialize()
            repository.addSteps(100)
            advanceUntilIdle()

            val result = repository.setDaySteps(TODAY.minusDays(1), 7_500)

            assertTrue(result.isSuccess)
            advanceUntilIdle()
            assertEquals(7_500, dao.stored()[TODAY.minusDays(1).toString()]?.steps)
            assertEquals(100, dao.stored()[TODAY.toString()]?.steps)
            assertEquals(100, repository.today.value.steps)
        }

    @Test
    fun `correcting today updates the live counter and keeps the raw baseline`() =
        runTest {
            val repository = repository()
            repository.initialize()
            advanceUntilIdle()
            repository.onRawCounter(1_000f)
            advanceUntilIdle()

            val result = repository.setDaySteps(TODAY, 4_000)

            assertTrue(result.isSuccess)
            assertEquals(4_000, repository.today.value.steps)
            advanceUntilIdle()
            assertEquals(4_000, dao.stored()[TODAY.toString()]?.steps)
            // The next counter event still adds only the delta since the previous raw reading.
            assertEquals(4_010, repository.onRawCounter(1_010f))
            advanceUntilIdle()
            assertEquals(4_010, dao.stored()[TODAY.toString()]?.steps)
        }

    @Test
    fun `a value above the daily maximum is clamped`() =
        runTest {
            val repository = repository()
            repository.initialize()
            advanceUntilIdle()

            repository.setDaySteps(TODAY.minusDays(1), StepDay.MAX_STEPS_PER_DAY + 5)
            advanceUntilIdle()

            assertEquals(StepDay.MAX_STEPS_PER_DAY, dao.stored()[TODAY.minusDays(1).toString()]?.steps)
        }

    @Test
    fun `a future day cannot be corrected`() =
        runTest {
            val repository = repository()
            repository.initialize()
            advanceUntilIdle()

            val result = repository.setDaySteps(TODAY.plusDays(1), 100)

            assertTrue(result.isFailure)
            assertEquals(null, dao.stored()[TODAY.plusDays(1).toString()])
        }

    @Test
    fun `imported days overwrite rows and an imported today updates the live counter`() =
        runTest {
            val repository = repository()
            repository.initialize()
            repository.addSteps(50)
            advanceUntilIdle()
            val days =
                listOf(
                    StepDay(TODAY.minusDays(2), 1_000),
                    StepDay(TODAY.minusDays(1), 2_000),
                    StepDay(TODAY, 3_000),
                )

            val result = repository.importDays(days)

            assertEquals(3, result.getOrThrow())
            assertEquals(3_000, repository.today.value.steps)
            advanceUntilIdle()
            assertEquals(1_000, dao.stored()[TODAY.minusDays(2).toString()]?.steps)
            assertEquals(2_000, dao.stored()[TODAY.minusDays(1).toString()]?.steps)
            assertEquals(3_000, dao.stored()[TODAY.toString()]?.steps)
        }

    @Test
    fun `an import with a future day is rejected before writing anything`() =
        runTest {
            val repository = repository()
            repository.initialize()
            advanceUntilIdle()

            val result =
                repository.importDays(
                    listOf(
                        StepDay(TODAY, 1_000),
                        StepDay(TODAY.plusDays(1), 2_000),
                    ),
                )

            assertTrue(result.isFailure)
            assertEquals(0, dao.stored()[TODAY.toString()]?.steps ?: 0)
            assertEquals(null, dao.stored()[TODAY.plusDays(1).toString()])
            assertEquals(0, repository.today.value.steps)
        }
}
