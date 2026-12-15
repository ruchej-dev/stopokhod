package com.stopokhod.app.core.data.debug

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.StepDebugEventKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

/** File-backed step debug recorder: switch persistence, delta calculation, motion and export. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
)
class FileStepDebugRepositoryTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = MutableClock()
    private var elapsed = 0L
    private val debugDirectory = File(context.filesDir, "step-debug")
    private val scopes = mutableListOf<CoroutineScope>()

    @Before
    fun setUp() {
        debugDirectory.deleteRecursively()
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
        debugDirectory.deleteRecursively()
    }

    private fun repository(): FileStepDebugRepository {
        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher())
        scopes += scope
        return FileStepDebugRepository(
            context = context,
            clock = clock,
            scope = scope,
            ioDispatcher = Dispatchers.Unconfined,
            elapsedRealtime = { elapsed },
        )
    }

    @Test
    fun `turning debug on starts a fresh report and accumulates raw steps`() =
        runTest {
            val repository = repository()
            repository.initialize()
            advanceUntilIdle()

            repository.setEnabled(true).getOrThrow()
            repository.recordRawCounter(1_000f, 0)
            repository.recordMotion(0.05f)
            repository.recordRawCounter(1_042f, 42)
            repository.recordRawCounter(1_052f, 52)
            advanceUntilIdle()

            val state = repository.state.value
            assertTrue(state.enabled)
            assertEquals(3, state.eventsCount)
            assertEquals(52, state.stepsAdded)
            assertEquals(52, state.stationarySteps)
            assertEquals(1_000f, state.rawStart)
            assertEquals(1_052f, state.rawLast)
            assertEquals(52, state.todaySteps)
            val events = repository.recentEvents(10)
            assertEquals(3, events.size)
            assertEquals(StepDebugEventKind.RAW_COUNTER, events.first().kind)
            assertEquals(42, events[1].delta)
            assertTrue(File(debugDirectory, "events.csv").readText().contains("RAW_COUNTER"))
        }

    @Test
    fun `motion windows are logged with their maximum deviation`() =
        runTest {
            val repository = repository()
            repository.initialize()
            advanceUntilIdle()
            repository.setEnabled(true).getOrThrow()

            elapsed = 0L
            repository.recordMotion(0.05f)
            elapsed = TimeUnit.SECONDS.toMillis(61)
            repository.recordMotion(0.30f)
            advanceUntilIdle()

            assertEquals(1, repository.state.value.motionEvents)
            val motion = repository.recentEvents(10).single { it.kind == StepDebugEventKind.MOTION }
            assertEquals(0.30f, motion.motion)
        }

    @Test
    fun `turning debug off keeps the report and turning it on clears it`() =
        runTest {
            val repository = repository()
            repository.initialize()
            advanceUntilIdle()
            repository.setEnabled(true).getOrThrow()
            repository.recordRawCounter(1_000f, 0)
            repository.recordRawCounter(1_010f, 10)
            advanceUntilIdle()

            repository.setEnabled(false).getOrThrow()
            advanceUntilIdle()
            assertFalse(repository.state.value.enabled)
            assertEquals(10, repository.state.value.stepsAdded)

            repository.setEnabled(true).getOrThrow()
            advanceUntilIdle()
            assertTrue(repository.state.value.enabled)
            assertEquals(0, repository.state.value.eventsCount)
            assertEquals(0, repository.state.value.stepsAdded)
            assertEquals(emptyList<Any>(), repository.recentEvents(10))
        }

    @Test
    fun `an enabled report survives a process restart`() =
        runTest {
            val first = repository()
            first.initialize()
            advanceUntilIdle()
            first.setEnabled(true).getOrThrow()
            first.recordRawCounter(1_000f, 0)
            advanceUntilIdle()

            val restarted = repository()
            restarted.initialize()
            advanceUntilIdle()

            assertTrue(restarted.state.value.enabled)
            assertEquals(1, restarted.state.value.eventsCount)
            assertEquals(1_000f, restarted.state.value.rawLast)
            restarted.recordRawCounter(1_015f, 15)
            advanceUntilIdle()
            assertEquals(15, restarted.state.value.stepsAdded)
        }

    @Test
    fun `export writes the report as csv and clear resets it`() =
        runTest {
            val repository = repository()
            repository.initialize()
            advanceUntilIdle()
            repository.setEnabled(true).getOrThrow()
            repository.recordRawCounter(1_000f, 0)
            repository.recordRawCounter(1_020f, 20)
            advanceUntilIdle()

            val target = File(tempFolder.root, "report.csv")
            val exported = repository.exportCsv(Uri.fromFile(target).toString()).getOrThrow()
            assertEquals(2, exported)
            val text = target.readText()
            assertTrue(text.startsWith("timestamp_ms,kind,raw,delta,today_steps,motion"))
            assertEquals(2, text.lines().count { it.contains("RAW_COUNTER") })

            repository.clear().getOrThrow()
            advanceUntilIdle()
            assertEquals(0, repository.state.value.eventsCount)
            assertTrue(repository.state.value.enabled)
            assertEquals(emptyList<Any>(), repository.recentEvents(10))
        }

    private class MutableClock : Clock {
        private var instant: Instant = Instant.parse("2024-05-15T10:00:00Z")

        override fun today(): LocalDate = instant.atZone(ZoneOffset.UTC).toLocalDate()

        override fun now(): Instant {
            instant = instant.plusSeconds(1)
            return instant
        }
    }
}
