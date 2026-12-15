package com.stopokhod.app.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.data.local.StepDayEntity
import com.stopokhod.app.core.data.local.StopokhodDatabase
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.RoutePoint
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutLap
import com.stopokhod.app.core.model.WorkoutSample
import com.stopokhod.app.core.model.WorkoutSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assume
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Three-year synthetic dataset benchmark for storage size and history query performance.
 *
 * Skipped in the normal suite; run explicitly with `STOPOKHOD_VOLUME_BENCH=1`:
 * `STOPOKHOD_VOLUME_BENCH=1 ./gradlew :core:data:testDebugUnitTest --tests '*StorageVolumeBenchmarkTest*' --info`
 *
 * Dataset: 1,096 step days and 468 workouts (3 per week for 3 years), each 45 minutes with a
 * 5-second GPS route and 5-second chart samples; every third workout is a 10-lap session.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
)
class StorageVolumeBenchmarkTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dbName = "volume-benchmark.db"
    private val clock = FixedBenchmarkClock()
    private lateinit var database: StopokhodDatabase
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Before
    fun setUp() {
        Assume.assumeTrue(
            "Set STOPOKHOD_VOLUME_BENCH=1 to run the three-year storage benchmark",
            System.getenv("STOPOKHOD_VOLUME_BENCH") == "1",
        )
        context.deleteDatabase(dbName)
        database =
            Room
                .databaseBuilder(context, StopokhodDatabase::class.java, dbName)
                .allowMainThreadQueries()
                .build()
    }

    @After
    fun tearDown() {
        if (::database.isInitialized) database.close()
        context.deleteDatabase(dbName)
        scope.cancel()
    }

    @Test
    @Suppress("LongMethod")
    fun `three years of history benchmark`() =
        runBlocking {
            val stepDao = database.stepDayDao()
            val workoutDao = database.workoutDao()
            val repository = RoomWorkoutRepository(workoutDao, database, clock, scope)

            val steps = threeYearSteps()
            val days = steps.size
            var routePoints = 0L
            var samples = 0L
            var laps = 0L
            var workouts = 0

            val insertStart = System.nanoTime()
            stepDao.upsertAll(steps.map { StepDayEntity(it.first.toString(), it.second, 0L) })
            for ((index, session) in threeYearSessions().withIndex()) {
                val id = repository.save(session).getOrThrow()
                check(id > 0)
                workouts++
                routePoints += session.route.size
                samples += session.samples.size
                laps += session.laps.size
                if ((index + 1) % 100 == 0) println("BENCHMARK inserted ${index + 1} workouts")
            }
            val insertMs = elapsedMs(insertStart)
            println(
                "BENCHMARK dataset days=$days workouts=$workouts routePoints=$routePoints samples=$samples laps=$laps",
            )
            println("BENCHMARK insertMs=$insertMs")

            val recentStart = System.nanoTime()
            val recent = repository.recentSessions.filter { it.isNotEmpty() }.first()
            val recentMs = elapsedMs(recentStart)

            val daysStart = System.nanoTime()
            val workoutDays = repository.workoutDays.filter { it.isNotEmpty() }.first()
            val daysMs = elapsedMs(daysStart)

            val targetDate = LocalDate.of(2024, 6, 17)
            val dayStart = System.nanoTime()
            val sessionsOnDay = repository.sessionsOn(targetDate).getOrThrow()
            val dayMs = elapsedMs(dayStart)

            val sessionId = recent.first().id
            val detailStart = System.nanoTime()
            val detail = repository.observeSession(sessionId).filterNotNull().first()
            val detailMs = elapsedMs(detailStart)

            // Old behavior: one query loads every session with all relations.
            val oldStart = System.nanoTime()
            val all = workoutDao.observeSessions().first()
            val oldMs = elapsedMs(oldStart)
            val oldPoints = all.sumOf { it.trackPoints.size }
            val oldSamples = all.sumOf { it.samples.size }

            val dbFile = context.getDatabasePath(dbName)
            val walFile = File(dbFile.path + "-wal")
            database.close()
            val diskBytes = dbFile.length() + walFile.length()

            println("BENCHMARK recentLimit=${recent.size} recentMs=$recentMs")
            println("BENCHMARK workoutDays=${workoutDays.size} daysMs=$daysMs")
            println("BENCHMARK sessionsOn($targetDate)=${sessionsOnDay.size} dayDetailsMs=$dayMs")
            println(
                "BENCHMARK sessionById(route=${detail?.route?.size},samples=${detail?.samples?.size}) " +
                    "detailMs=$detailMs",
            )
            println(
                "BENCHMARK oldFullLoad sessions=${all.size} points=$oldPoints " +
                    "samples=$oldSamples oldMs=$oldMs",
            )
            println("BENCHMARK databaseBytes=$diskBytes megabytes=${diskBytes / (1024.0 * 1024.0)}")
        }

    private fun threeYearSteps(): List<Pair<LocalDate, Int>> {
        val end = clock.today()
        val start = end.minusYears(3).plusDays(1)
        val result = ArrayList<Pair<LocalDate, Int>>(1100)
        var day = start
        var index = 0
        while (!day.isAfter(end)) {
            result += day to (3_000 + (index % 14) * 500)
            day = day.plusDays(1)
            index++
        }
        return result
    }

    private fun threeYearSessions(): List<WorkoutSession> {
        val end = clock.today()
        val start = end.minusYears(3).plusDays(1)
        val sessions = ArrayList<WorkoutSession>(500)
        var day = start
        var index = 0
        while (!day.isAfter(end)) {
            listOf(0L, 2L, 5L).forEachIndexed { slot, offset ->
                val date = day.plusDays(offset)
                if (!date.isAfter(end)) {
                    val started =
                        date
                            .atTime(7 + slot * 5, 30)
                            .toInstant(ZoneOffset.UTC)
                            .toEpochMilli()
                    sessions += syntheticSession(index.toLong() + 1, started, index)
                    index++
                }
            }
            day = day.plusWeeks(1)
        }
        return sessions
    }

    @Suppress("LongMethod")
    private fun syntheticSession(
        id: Long,
        startedAtEpochMs: Long,
        seed: Int,
    ): WorkoutSession {
        val durationMs = 45 * 60_000L
        val steps = 5_000 + (seed % 7) * 120
        val distance = 5_000f + (seed % 5) * 150f
        val sampleCount = (durationMs / SAMPLE_INTERVAL_MS).toInt()
        val samples =
            (0..sampleCount).map { i ->
                val elapsed = i * SAMPLE_INTERVAL_MS
                WorkoutSample(
                    elapsedMs = elapsed,
                    distanceMeters = distance * i / sampleCount,
                    speedKmh = 6.2f + (i % 5) * 0.1f,
                    steps = steps * i / sampleCount,
                )
            }
        val route =
            (0..sampleCount).map { i ->
                val angle = i * 0.002 + seed * 0.01
                RoutePoint(
                    latitude = 50.65 + i * 0.00002 + kotlin.math.sin(angle) * 0.001,
                    longitude = 36.18 + i * 0.00003 + kotlin.math.cos(angle) * 0.001,
                    elapsedMs = i * SAMPLE_INTERVAL_MS,
                    accuracyMeters = 5f,
                )
            }
        val isLaps = seed % 3 == 0
        val laps =
            if (!isLaps) {
                emptyList()
            } else {
                (1..10).map { lap ->
                    WorkoutLap(
                        index = lap,
                        durationMs = durationMs / 10,
                        steps = steps / 10,
                        distanceMeters = 400f,
                        averageSpeedKmh = 5.2f,
                    )
                }
            }
        val ended = startedAtEpochMs + durationMs
        return WorkoutSession(
            id = 0,
            name = if (seed % 11 == 0) "Long run #$seed" else null,
            startedAtEpochMs = startedAtEpochMs,
            endedAtEpochMs = ended,
            activeDurationMs = durationMs,
            steps = steps,
            distanceMeters = if (isLaps) 4_000f else distance,
            averageSpeedKmh = 6.2f,
            maxSpeedKmh = 7.1f,
            stepLengthCm = 72f,
            source = StepSourceType.STEP_COUNTER,
            kind = if (isLaps) WorkoutKind.LAPS else WorkoutKind.FREE,
            lapLengthMeters = if (isLaps) 400f else null,
            goalLaps = if (isLaps) 10 else null,
            usesGpsDistance = !isLaps,
            route = route,
            laps = laps,
            samples = samples,
        )
    }

    private fun elapsedMs(startNanos: Long): Long = (System.nanoTime() - startNanos) / 1_000_000L

    private class FixedBenchmarkClock : Clock {
        private val today = LocalDate.of(2025, 5, 15)

        override fun today(): LocalDate = today

        override fun now(): Instant = today.atStartOfDay().toInstant(ZoneOffset.UTC)

        override fun zone(): ZoneOffset = ZoneOffset.UTC
    }

    private companion object {
        const val SAMPLE_INTERVAL_MS = 5_000L
    }
}
