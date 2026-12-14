package com.stopokhod.app.data

import app.cash.turbine.test
import com.stopokhod.app.data.local.FakeMetaDao
import com.stopokhod.app.data.local.FakeStepDayDao
import com.stopokhod.app.data.local.MetaEntity
import com.stopokhod.app.data.local.MetaKeys
import com.stopokhod.app.data.local.StepDayEntity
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

    /**
     * The repository owns long-lived coroutines, so tests give it a scope on the test scheduler
     * instead of a child of the test coroutine (which [advanceUntilIdle] cannot drive).
     */
    private fun TestScope.repository(legacy: LegacySteps? = null) =
        StepRepository(
            dao = dao,
            metaDao = metaDao,
            clock = clock,
            scope = CoroutineScope(StandardTestDispatcher(testScheduler)),
            legacy = legacy,
        )

    @Test
    fun `added steps are visible immediately and persisted`() =
        runTest {
            val repository = repository()
            repository.initialize()
            advanceUntilIdle()

            assertEquals(120, repository.addSteps(120))
            assertEquals(120, repository.todaySteps.value)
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
            assertEquals(0, repository.todaySteps.value)
        }

    @Test
    fun `reset after midnight does not overwrite yesterday`() =
        runTest {
            val repository = repository()
            repository.initialize()
            repository.addSteps(300)
            advanceUntilIdle()

            clock.date = TODAY.plusDays(1)
            repository.resetToday()
            advanceUntilIdle()

            assertEquals(300, dao.stored()[TODAY.toString()]?.steps)
            assertEquals(0, dao.stored()[TODAY.plusDays(1).toString()]?.steps)
            assertEquals(0, repository.todaySteps.value)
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

            assertEquals(500, restarted.todaySteps.value)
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

            assertEquals(500, restarted.todaySteps.value)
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
                assertEquals(250, history[TODAY])
            }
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
            assertEquals(900, repository.todaySteps.value)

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
    }

    private companion object {
        val TODAY: LocalDate = LocalDate.of(2024, 5, 15)
    }
}
