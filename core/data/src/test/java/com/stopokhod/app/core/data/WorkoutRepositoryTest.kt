package com.stopokhod.app.core.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.data.local.StopokhodDatabase
import com.stopokhod.app.core.data.local.WorkoutDao
import com.stopokhod.app.core.model.RoutePoint
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutLap
import com.stopokhod.app.core.model.WorkoutSample
import com.stopokhod.app.core.model.WorkoutSession
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Real SQLite through Room: session storage with laps and chart samples, and the history wipe. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
)
class WorkoutRepositoryTest {
    private lateinit var database: StopokhodDatabase
    private lateinit var dao: WorkoutDao

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    StopokhodDatabase::class.java,
                ).allowMainThreadQueries()
                .build()
        dao = database.workoutDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `a saved session is observed with laps and samples`() =
        runTest {
            val repository = RoomWorkoutRepository(dao, database, backgroundScope)
            val session = sampleSession()

            val id = repository.save(session).getOrThrow()
            val observed = repository.sessions.first { it.isNotEmpty() }.single()

            assertEquals(id, observed.id)
            assertEquals(2, observed.steps)
            assertEquals(StepSourceType.STEP_DETECTOR, observed.source)
            assertEquals(WorkoutKind.LAPS, observed.kind)
            assertEquals(400f, observed.lapLengthMeters ?: 0f, 0.01f)
            assertEquals(10, observed.goalLaps)
            assertEquals(2, observed.route.size)
            assertEquals(55.75, observed.route[0].latitude, 0.0001)
            assertEquals(60_000L, observed.route[1].elapsedMs)
            assertTrue(observed.usesGpsDistance)
            assertEquals(listOf(1, 2), observed.laps.map { it.index })
            assertEquals(listOf(0L, 5_000L), observed.samples.map { it.elapsedMs })
        }

    @Test
    fun `sessions are ordered newest first`() =
        runTest {
            val repository = RoomWorkoutRepository(dao, database, backgroundScope)
            repository.save(sampleSession(startedAt = 1_000L))
            repository.save(sampleSession(startedAt = 5_000L))

            val observed = repository.sessions.first { it.size == 2 }

            assertEquals(listOf(5_000L, 1_000L), observed.map { it.startedAtEpochMs })
        }

    @Test
    fun `delete removes only the selected session and its details`() =
        runTest {
            val repository = RoomWorkoutRepository(dao, database, backgroundScope)
            val firstId = repository.save(sampleSession(startedAt = 1_000L)).getOrThrow()
            val secondId = repository.save(sampleSession(startedAt = 5_000L)).getOrThrow()
            repository.sessions.first { it.size == 2 }

            val result = repository.delete(firstId)

            assertTrue(result.isSuccess)
            val remaining = repository.sessions.first { it.size == 1 }.single()
            assertEquals(secondId, remaining.id)
            assertEquals(5_000L, remaining.startedAtEpochMs)
            assertEquals(2, remaining.laps.size)
            assertEquals(2, remaining.samples.size)
            assertEquals(2, remaining.route.size)
        }

    @Test
    fun `deleteAll removes sessions laps and samples`() =
        runTest {
            val repository = RoomWorkoutRepository(dao, database, backgroundScope)
            repository.save(sampleSession())
            repository.sessions.first { it.isNotEmpty() }

            val result = repository.deleteAll()

            assertTrue(result.isSuccess)
            assertTrue(repository.sessions.first { it.isEmpty() }.isEmpty())
        }

    private fun sampleSession(startedAt: Long = 1_000L) =
        WorkoutSession(
            startedAtEpochMs = startedAt,
            endedAtEpochMs = startedAt + 10_000L,
            activeDurationMs = 10_000L,
            steps = 2,
            distanceMeters = 1.5f,
            averageSpeedKmh = 0.54f,
            maxSpeedKmh = 0.8f,
            stepLengthCm = 75f,
            source = StepSourceType.STEP_DETECTOR,
            kind = WorkoutKind.LAPS,
            lapLengthMeters = 400f,
            goalLaps = 10,
            usesGpsDistance = true,
            route =
                listOf(
                    RoutePoint(55.75, 37.60, 0L, 5f),
                    RoutePoint(55.76, 37.63, 60_000L, 7f),
                ),
            laps =
                listOf(
                    WorkoutLap(1, 5_000L, 1, 0.75f, 0.54f),
                    WorkoutLap(2, 5_000L, 1, 0.75f, 0.54f),
                ),
            samples =
                listOf(
                    WorkoutSample(0L, 0f, 0f, 0),
                    WorkoutSample(5_000L, 0.75f, 0.54f, 1),
                ),
        )
}
