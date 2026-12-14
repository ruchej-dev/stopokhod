package com.stopokhod.app.core.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Real SQLite through Room: queries, conflict handling and retention (docs/REFACTOR_PLAN.md R2.1). */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
)
class StepDayDaoTest {
    private lateinit var database: StopokhodDatabase
    private lateinit var dao: StepDayDao
    private lateinit var metaDao: MetaDao

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    StopokhodDatabase::class.java,
                ).allowMainThreadQueries()
                .build()
        dao = database.stepDayDao()
        metaDao = database.metaDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `upsert replaces the row for the same day`() =
        runTest {
            dao.upsert(entity("2024-05-01", 100))
            dao.upsert(entity("2024-05-01", 250))

            assertEquals(250, dao.get("2024-05-01")?.steps)
        }

    @Test
    fun `range query returns ordered days inside the window`() =
        runTest {
            listOf("2024-04-30" to 1, "2024-05-01" to 2, "2024-05-02" to 3, "2024-05-03" to 4)
                .forEach { (date, steps) -> dao.upsert(entity(date, steps)) }

            val range = dao.observeRange("2024-04-30", "2024-05-02").first()

            assertEquals(listOf("2024-04-30", "2024-05-01", "2024-05-02"), range.map { it.date })
        }

    @Test
    fun `observeAll is ordered by date`() =
        runTest {
            dao.upsert(entity("2024-05-02", 2))
            dao.upsert(entity("2024-04-30", 1))

            assertEquals(listOf("2024-04-30", "2024-05-02"), dao.observeAll().first().map { it.date })
        }

    @Test
    fun `insertIfAbsent never overwrites an existing day`() =
        runTest {
            dao.upsert(entity("2024-05-01", 100))

            dao.insertIfAbsent(listOf(entity("2024-05-01", 999), entity("2024-05-02", 50)))

            assertEquals(100, dao.get("2024-05-01")?.steps)
            assertEquals(50, dao.get("2024-05-02")?.steps)
        }

    @Test
    fun `upsertAll writes every row`() =
        runTest {
            dao.upsertAll(listOf(entity("2024-05-01", 1), entity("2024-05-02", 2)))

            assertEquals(2, dao.observeAll().first().size)
        }

    @Test
    fun `trim removes days outside the retention window`() =
        runTest {
            dao.upsertAll(
                listOf(entity("2023-01-01", 1), entity("2023-05-16", 2), entity("2023-05-17", 3)),
            )

            val removed = dao.trim("2023-05-16")

            assertEquals(1, removed)
            assertNull(dao.get("2023-01-01"))
            assertEquals(2, dao.get("2023-05-16")?.steps)
        }

    @Test
    fun `meta table stores and reads values`() =
        runTest {
            metaDao.put(MetaEntity(MetaKeys.LEGACY_IMPORTED_AT, "2024-05-15T00:00:00Z"))

            assertEquals("2024-05-15T00:00:00Z", metaDao.get(MetaKeys.LEGACY_IMPORTED_AT))
            assertNull(metaDao.get(MetaKeys.LAST_RAW))
        }

    @Test
    fun `deleteAll clears history and markers`() =
        runTest {
            dao.upsert(entity("2024-05-01", 1))
            metaDao.put(MetaEntity(MetaKeys.LAST_DAY, "2024-05-01"))

            dao.deleteAll()
            metaDao.deleteAll()

            assertEquals(0, dao.observeAll().first().size)
            assertNull(metaDao.get(MetaKeys.LAST_DAY))
        }

    @Test
    fun `date keys round trip through the domain mapper`() {
        val day = StepDayEntity(date = "2024-05-01", steps = 42, updatedAtEpochMs = 0)

        val domain = day.toStepDay()

        assertEquals(LocalDate.of(2024, 5, 1), domain?.date)
        assertEquals(42, domain?.steps)
        assertEquals("2024-05-01", domain?.date?.toStorageKey())
    }

    @Test
    fun `malformed date keys are skipped instead of crashing`() {
        val domain = StepDayEntity(date = "01.05.2024", steps = 42, updatedAtEpochMs = 0).toStepDay()

        assertNull(domain)
    }

    private fun entity(
        date: String,
        steps: Int,
    ) = StepDayEntity(date = date, steps = steps, updatedAtEpochMs = 0)
}
