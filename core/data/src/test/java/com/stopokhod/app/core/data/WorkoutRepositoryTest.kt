package com.stopokhod.app.core.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.data.local.StopokhodDatabase
import com.stopokhod.app.core.data.local.WorkoutDao
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.RoutePoint
import com.stopokhod.app.core.model.RouteStop
import com.stopokhod.app.core.model.RouteTransport
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutLap
import com.stopokhod.app.core.model.WorkoutSample
import com.stopokhod.app.core.model.WorkoutSession
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

/** Real SQLite through Room: session storage with laps/samples, soft delete, trash restore and purge. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
)
class WorkoutRepositoryTest {
    private lateinit var database: StopokhodDatabase
    private lateinit var dao: WorkoutDao
    private val clock = FixedClock()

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

    private fun TestScope.repository() = RoomWorkoutRepository(dao, database, clock, backgroundScope)

    @Test
    fun `a saved session is observed with laps and samples`() =
        runTest {
            val repository = repository()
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
            assertEquals(null, observed.deletedAtEpochMs)
            assertEquals(listOf(1, 2), observed.laps.map { it.index })
            assertEquals(listOf(0L, 5_000L), observed.samples.map { it.elapsedMs })
            assertEquals(0f, observed.samples[0].motionMps2, 0.001f)
            assertEquals(1.25f, observed.samples[1].motionMps2, 0.001f)
        }

    @Test
    fun `sessions are ordered newest first`() =
        runTest {
            val repository = repository()
            repository.save(sampleSession(startedAt = 1_000L))
            repository.save(sampleSession(startedAt = 5_000L))

            val observed = repository.sessions.first { it.size == 2 }

            assertEquals(listOf(5_000L, 1_000L), observed.map { it.startedAtEpochMs })
        }

    @Test
    fun `moving a session to trash keeps its details and removes it from history`() =
        runTest {
            val repository = repository()
            val firstId = repository.save(sampleSession(startedAt = 1_000L)).getOrThrow()
            val secondId = repository.save(sampleSession(startedAt = 5_000L)).getOrThrow()
            repository.sessions.first { it.size == 2 }

            val result = repository.moveToTrash(firstId)

            assertTrue(result.isSuccess)
            val remaining = repository.sessions.first { it.size == 1 }.single()
            assertEquals(secondId, remaining.id)
            val trashed = repository.trash.first { it.size == 1 }.single()
            assertEquals(firstId, trashed.id)
            assertEquals(clock.nowMs, trashed.deletedAtEpochMs)
            assertEquals(2, trashed.laps.size)
            assertEquals(2, trashed.samples.size)
            assertEquals(2, trashed.route.size)
            assertEquals(listOf(secondId), repository.snapshot().getOrThrow().map { it.id })
        }

    @Test
    fun `a trashed session can be restored`() =
        runTest {
            val repository = repository()
            val id = repository.save(sampleSession()).getOrThrow()
            repository.moveToTrash(id)
            repository.trash.first { it.size == 1 }

            val result = repository.restore(id)

            assertTrue(result.isSuccess)
            val active = repository.sessions.first { it.isNotEmpty() }.single()
            assertEquals(id, active.id)
            assertEquals(null, active.deletedAtEpochMs)
            assertTrue(repository.trash.first { it.isEmpty() }.isEmpty())
        }

    @Test
    fun `moveAllToTrash keeps existing trash timestamps and moves only active sessions`() =
        runTest {
            val repository = repository()
            val oldId = repository.save(sampleSession(startedAt = 1_000L)).getOrThrow()
            val newId = repository.save(sampleSession(startedAt = 5_000L)).getOrThrow()
            val firstDeleteAt = clock.nowMs
            repository.moveToTrash(oldId)
            repository.trash.first { it.size == 1 }
            clock.nowMs = firstDeleteAt + 100_000L

            val result = repository.moveAllToTrash()

            assertTrue(result.isSuccess)
            assertTrue(repository.sessions.first { it.isEmpty() }.isEmpty())
            val trash = repository.trash.first { it.size == 2 }
            assertEquals(firstDeleteAt, trash.first { it.id == oldId }.deletedAtEpochMs)
            assertEquals(firstDeleteAt + 100_000L, trash.first { it.id == newId }.deletedAtEpochMs)
        }

    @Test
    fun `emptyTrash permanently deletes only trashed sessions`() =
        runTest {
            val repository = repository()
            val trashedId = repository.save(sampleSession(startedAt = 1_000L)).getOrThrow()
            val activeId = repository.save(sampleSession(startedAt = 5_000L)).getOrThrow()
            repository.moveToTrash(trashedId)
            repository.trash.first { it.size == 1 }

            val result = repository.emptyTrash()

            assertTrue(result.isSuccess)
            assertTrue(repository.trash.first { it.isEmpty() }.isEmpty())
            val active = repository.sessions.first { it.size == 1 }.single()
            assertEquals(activeId, active.id)
            assertEquals(listOf(activeId), repository.snapshot().getOrThrow().map { it.id })
        }

    @Test
    fun `purgeExpired removes only sessions past the retention window`() =
        runTest {
            val repository = repository()
            val oldId = repository.save(sampleSession(startedAt = 1_000L)).getOrThrow()
            val freshId = repository.save(sampleSession(startedAt = 5_000L)).getOrThrow()
            clock.nowMs = BASE_NOW
            repository.moveToTrash(oldId)
            clock.nowMs = BASE_NOW + 3 * DAY_MS
            repository.moveToTrash(freshId)
            repository.trash.first { it.size == 2 }
            clock.nowMs = BASE_NOW + 4 * DAY_MS

            val purged = repository.purgeExpired(retentionDays = 3).getOrThrow()

            assertEquals(1, purged)
            val left = repository.trash.first { it.size == 1 }.single()
            assertEquals(freshId, left.id)
            assertEquals(listOf(freshId), repository.trash.value.map { it.id })
        }

    @Test
    fun `deleteAll removes sessions laps samples and trash`() =
        runTest {
            val repository = repository()
            val id = repository.save(sampleSession()).getOrThrow()
            repository.moveToTrash(id)
            repository.trash.first { it.size == 1 }

            val result = repository.deleteAll()

            assertTrue(result.isSuccess)
            assertTrue(repository.trash.first { it.isEmpty() }.isEmpty())
            assertTrue(repository.sessions.first { it.isEmpty() }.isEmpty())
            assertTrue(repository.snapshot().getOrThrow().isEmpty())
        }

    @Test
    fun `renaming a session persists the normalized name and clearing removes it`() =
        runTest {
            val repository = repository()
            val id = repository.save(sampleSession()).getOrThrow()

            assertTrue(repository.rename(id, "  Morning loop  ").isSuccess)
            assertEquals("Morning loop", repository.observeSession(id).first { it != null }?.name)

            assertTrue(repository.rename(id, "   ").isSuccess)
            assertEquals(null, repository.observeSession(id).first { it?.name == null }?.name)
        }

    @Test
    fun `recent sessions are limited while all sessions remain available`() =
        runTest {
            val repository = repository()
            repeat(25) { index ->
                repository.save(sampleSession(startedAt = 1_000L + index * 100_000L))
            }

            val recent = repository.recentSessions.first { it.size == 20 }
            assertEquals(25, repository.sessions.first { it.size == 25 }.size)
            assertEquals(20, recent.size)
            assertEquals(1_000L + 24 * 100_000L, recent.first().startedAtEpochMs)
        }

    @Test
    fun `workout days group sessions by local calendar date`() =
        runTest {
            clock.nowMs = Instant.parse("2024-05-15T12:00:00Z").toEpochMilli()
            val repository = repository()
            val dayOne = Instant.parse("2024-05-14T09:00:00Z").toEpochMilli()
            val dayTwo = Instant.parse("2024-05-15T09:00:00Z").toEpochMilli()
            repository.save(sampleSession(startedAt = dayOne))
            repository.save(sampleSession(startedAt = dayOne + 3_600_000L))
            repository.save(sampleSession(startedAt = dayTwo))

            val days = repository.workoutDays.first { it.isNotEmpty() }

            assertEquals(mapOf(LocalDate.of(2024, 5, 14) to 2, LocalDate.of(2024, 5, 15) to 1), days)
        }

    @Test
    fun `sessions on a date return only that day and order newest first`() =
        runTest {
            clock.nowMs = Instant.parse("2024-05-15T12:00:00Z").toEpochMilli()
            val repository = repository()
            val day = Instant.parse("2024-05-14T09:00:00Z").toEpochMilli()
            repository.save(sampleSession(startedAt = day))
            repository.save(sampleSession(startedAt = day + 3_600_000L))
            repository.save(sampleSession(startedAt = Instant.parse("2024-05-15T09:00:00Z").toEpochMilli()))

            val sessions = repository.sessionsOn(LocalDate.of(2024, 5, 14)).getOrThrow()

            assertEquals(2, sessions.size)
            assertEquals(day + 3_600_000L, sessions.first().startedAtEpochMs)
        }

    @Test
    fun `deleteRange removes only sessions in the range with all details`() =
        runTest {
            val repository = repository()
            val oldId = repository.save(sampleSession(startedAt = 1_000L)).getOrThrow()
            val newId = repository.save(sampleSession(startedAt = 100_000L)).getOrThrow()
            repository.sessions.first { it.size == 2 }

            val deleted = repository.deleteRange(0L, 50_000L).getOrThrow()

            assertEquals(1, deleted)
            val remaining = repository.sessions.first { it.size == 1 }.single()
            assertEquals(newId, remaining.id)
            assertTrue(repository.countInRange(0L, 50_000L).getOrThrow() == 0)
            assertEquals(1, repository.countActive().getOrThrow())
            assertTrue(repository.observeSession(oldId).first() == null)
        }

    @Test
    @Suppress("LongMethod")
    fun `motion validation transport stops and peak aggregates round trip`() =
        runTest {
            val repository = repository()
            val session =
                sampleSession().copy(
                    route =
                        listOf(
                            RoutePoint(55.75, 37.60, 0L, 5f, motionConfirmed = true, motionConfidence = 0.9f),
                            RoutePoint(55.76, 37.63, 60_000L, 7f, motionConfirmed = false, motionConfidence = 0.8f),
                        ),
                    samples =
                        listOf(
                            WorkoutSample(
                                elapsedMs = 5_000L,
                                distanceMeters = 0.75f,
                                speedKmh = 0.54f,
                                steps = 1,
                                motionMps2 = 1.25f,
                                peakMotionMps2 = 2.4f,
                                motionPeakCount = 3,
                                lateralPeakMps2 = 0.8f,
                                motionSampleCount = 50,
                            ),
                        ),
                    stops =
                        listOf(
                            RouteStop(
                                startElapsedMs = 10_000L,
                                endElapsedMs = 220_000L,
                                durationMs = 210_000L,
                                steps = 120,
                                distanceMeters = 85f,
                                latitude = 55.751,
                                longitude = 37.601,
                                radiusMeters = 50f,
                            ),
                        ),
                    routeTransport = RouteTransport.CAR,
                    routeTransportConfidence = 0.9f,
                    motionValidated = true,
                    motionConfirmedDistanceMeters = 20f,
                    motionUnconfirmedDistanceMeters = 5f,
                    motionGapConfirmedMs = 30_000L,
                    motionGapUnconfirmedMs = 10_000L,
                )

            val id = repository.save(session).getOrThrow()
            val observed = repository.observeSession(id).first { it != null }!!

            assertEquals(RouteTransport.CAR, observed.routeTransport)
            assertEquals(0.9f, observed.routeTransportConfidence, 0.001f)
            assertTrue(observed.motionValidated)
            assertEquals(20f, observed.motionConfirmedDistanceMeters, 0.001f)
            assertEquals(5f, observed.motionUnconfirmedDistanceMeters, 0.001f)
            assertEquals(30_000L, observed.motionGapConfirmedMs)
            assertEquals(10_000L, observed.motionGapUnconfirmedMs)
            assertEquals(true, observed.route.first().motionConfirmed)
            assertEquals(0.9f, observed.route.first().motionConfidence ?: 0f, 0.001f)
            val stop = observed.stops.single()
            assertEquals(210_000L, stop.durationMs)
            assertEquals(120, stop.steps)
            assertEquals(50f, stop.radiusMeters, 0.001f)
            val sample = observed.samples.single()
            assertEquals(2.4f, sample.peakMotionMps2, 0.001f)
            assertEquals(3, sample.motionPeakCount)
            assertEquals(0.8f, sample.lateralPeakMps2, 0.001f)
            assertEquals(50, sample.motionSampleCount)
        }

    @Test
    fun `deleting all and purging trash remove stops too`() =
        runTest {
            val repository = repository()
            val id =
                repository
                    .save(
                        sampleSession().copy(
                            stops =
                                listOf(
                                    RouteStop(
                                        startElapsedMs = 0L,
                                        endElapsedMs = 200_000L,
                                        durationMs = 200_000L,
                                        steps = 10,
                                        distanceMeters = 20f,
                                        latitude = 55.75,
                                        longitude = 37.60,
                                        radiusMeters = 50f,
                                    ),
                                ),
                        ),
                    ).getOrThrow()
            repository.moveToTrash(id)
            repository.trash.first { it.size == 1 }

            assertTrue(repository.emptyTrash().isSuccess)
            assertTrue(repository.trash.first { it.isEmpty() }.isEmpty())
        }

    private class FixedClock : Clock {
        var nowMs: Long = BASE_NOW

        override fun today(): LocalDate = Instant.ofEpochMilli(nowMs).atZone(ZoneOffset.UTC).toLocalDate()

        override fun now(): Instant = Instant.ofEpochMilli(nowMs)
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
                    WorkoutSample(5_000L, 0.75f, 0.54f, 1, motionMps2 = 1.25f),
                ),
        )

    private companion object {
        const val BASE_NOW = 1_700_000_000_000L
        const val DAY_MS = 24 * 60 * 60 * 1000L
    }
}
