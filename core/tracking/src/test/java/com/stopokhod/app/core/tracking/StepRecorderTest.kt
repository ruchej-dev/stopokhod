package com.stopokhod.app.core.tracking

import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.debug.StepDebugSink
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepDay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Routing of sensor output to the repository and the buffer (docs/REFACTOR_PLAN.md R3.3, O1). */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
)
class StepRecorderTest {
    private var now = 0L
    private val steps = FakeTrackingSteps()
    private val flushed = mutableListOf<Int>()
    private var notified = 0
    private val buffer =
        StepBuffer(
            now = { now },
            flush = { delta -> flushed += delta },
            notify = { notified++ },
        )
    private val recorder = StepRecorder(steps, { Sensitivity.Default }, buffer)

    @Test
    fun `detector steps are batched and flushed with the current sensitivity`() {
        onSensorThread { recorder.onSteps(3) }
        onSensorThread { recorder.onSteps(2) }

        assertEquals(emptyList<Int>(), flushed)

        now = 3_000L
        onSensorThread { recorder.onSteps(1) }

        assertEquals(listOf(6), flushed)
    }

    @Test
    fun `a burst of a hundred steps flushes immediately`() {
        onSensorThread { recorder.onSteps(100) }

        assertEquals(listOf(100), flushed)
        assertEquals(1, notified)
    }

    @Test
    fun `raw counter events go to the repository and notify the notification`() {
        onSensorThread { recorder.onRawCounter(1_500f) }
        onSensorThread { recorder.onRawCounter(1_650f) }

        assertEquals(listOf(1_500f, 1_650f), steps.rawValues)
        assertEquals(listOf(Sensitivity.Default, Sensitivity.Default), steps.sensitivities)
        assertEquals(2, notified)
    }

    @Test
    fun `step events are forwarded to the debug sink`() {
        val debug = FakeDebugSink()
        val recordingRecorder = StepRecorder(steps, { Sensitivity.Default }, buffer, debug)

        onSensorThread {
            recordingRecorder.onRawCounter(1_500f)
            recordingRecorder.onSteps(4)
        }

        assertEquals(listOf(1_500f to 1_500), debug.rawEvents)
        assertEquals(listOf(4), debug.deltas)
    }

    @Test
    fun `a callback on the main thread is rejected in debug builds`() {
        assertThrows(IllegalStateException::class.java) {
            recorder.onSteps(1)
        }
    }

    private fun onSensorThread(block: () -> Unit) {
        val executor = Executors.newSingleThreadExecutor()
        try {
            executor.submit(block).get(5, TimeUnit.SECONDS)
        } finally {
            executor.shutdownNow()
        }
    }

    private class FakeDebugSink : StepDebugSink {
        val rawEvents = mutableListOf<Pair<Float, Int>>()
        val deltas = mutableListOf<Int>()

        override fun recordRawCounter(
            raw: Float,
            todaySteps: Int,
        ) {
            rawEvents += raw to todaySteps
        }

        override fun recordStepDelta(
            delta: Int,
            todaySteps: Int,
        ) {
            deltas += delta
        }

        override fun recordMotion(deviationMps2: Float) = Unit
    }

    private class FakeTrackingSteps : StepRepository {
        private val todayFlow = MutableStateFlow(StepDay(LocalDate.of(2024, 5, 15), 0))
        override val today: StateFlow<StepDay> = todayFlow
        override val history: StateFlow<List<StepDay>> = MutableStateFlow(emptyList())
        val rawValues = mutableListOf<Float>()
        val sensitivities = mutableListOf<Sensitivity>()

        override fun initialize() = Unit

        override fun syncDay() = Unit

        override fun onRawCounter(
            raw: Float,
            sensitivity: Sensitivity,
        ): Int {
            rawValues += raw
            sensitivities += sensitivity
            return raw.toInt()
        }

        override fun addSteps(
            delta: Int,
            sensitivity: Sensitivity,
        ): Int = 0

        override fun setTodaySteps(steps: Int) = Unit

        override suspend fun setDaySteps(
            date: java.time.LocalDate,
            steps: Int,
        ): Result<Unit> = Result.success(Unit)

        override suspend fun importDays(days: List<com.stopokhod.app.core.model.StepDay>): Result<Int> =
            Result.success(days.size)

        override suspend fun deleteAll(): Result<Unit> = Result.success(Unit)
    }
}
