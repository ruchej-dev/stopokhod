package com.stopokhod.app.core.data.debug

import android.content.ContentResolver
import android.content.Context
import android.util.Log
import androidx.core.net.toUri
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.StepDebugEvent
import com.stopokhod.app.core.model.StepDebugEventKind
import com.stopokhod.app.core.model.StepDebugState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

/**
 * File-backed [StepDebugRepository].
 *
 * The switch lives in `filesDir/step-debug/enabled`, the report in `filesDir/step-debug/events.csv`.
 * Sensor callbacks only enqueue an in-memory event; a writer coroutine batches disk appends on the
 * injected I/O dispatcher, so the sensor thread never blocks (docs/AGENTS.md §4 rule 14).
 */
@Suppress("TooGenericExceptionCaught", "TooManyFunctions")
internal class FileStepDebugRepository(
    context: Context,
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val elapsedRealtime: () -> Long = android.os.SystemClock::elapsedRealtime,
) : StepDebugRepository {
    private val directory = File(context.applicationContext.filesDir, DIR_NAME)
    private val enabledFile = File(directory, ENABLED_FILE)
    private val eventsFile = File(directory, EVENTS_FILE)
    private val resolver: ContentResolver = context.applicationContext.contentResolver

    private val _state = MutableStateFlow(StepDebugState())
    override val state: StateFlow<StepDebugState> = _state.asStateFlow()

    private val events = Channel<StepDebugEvent>(Channel.UNLIMITED)
    private val fileMutex = Mutex()
    private val metricsLock = Any()
    private val started = AtomicBoolean(false)

    private var lastRaw: Float? = null

    @Volatile
    private var latestMotion: Float? = null
    private var motionWindowStartedAt = NO_MOTION_WINDOW
    private var motionWindowMax = 0f

    override fun initialize() {
        if (!started.compareAndSet(false, true)) return
        scope.launch { writerLoop() }
        scope.launch { load() }
    }

    override fun recordRawCounter(
        raw: Float,
        todaySteps: Int,
    ) {
        if (!_state.value.enabled) return
        val now = clock.now().toEpochMilli()
        val delta =
            synchronized(metricsLock) {
                val previous = lastRaw
                val added =
                    when {
                        previous == null -> 0
                        raw < previous -> raw.toInt().coerceAtLeast(0)
                        else -> (raw - previous).toInt()
                    }
                lastRaw = raw
                added
            }
        val motion = latestMotion
        val event = StepDebugEvent(now, StepDebugEventKind.RAW_COUNTER, raw, delta, todaySteps, motion)
        enqueue(event)
        _state.update { current ->
            current.copy(
                eventsCount = current.eventsCount + 1,
                stepsAdded = current.stepsAdded + delta,
                stationarySteps = current.stationarySteps + if (isQuiet(motion)) delta else 0,
                rawStart = current.rawStart ?: raw,
                rawLast = raw,
                todaySteps = todaySteps,
                lastEventAtMs = now,
            )
        }
    }

    override fun recordStepDelta(
        delta: Int,
        todaySteps: Int,
    ) {
        if (!_state.value.enabled) return
        val now = clock.now().toEpochMilli()
        val safeDelta = delta.coerceAtLeast(0)
        val motion = latestMotion
        val event = StepDebugEvent(now, StepDebugEventKind.STEP_DELTA, null, safeDelta, todaySteps, motion)
        enqueue(event)
        _state.update { current ->
            current.copy(
                eventsCount = current.eventsCount + 1,
                stepsAdded = current.stepsAdded + safeDelta,
                stationarySteps = current.stationarySteps + if (isQuiet(motion)) safeDelta else 0,
                todaySteps = todaySteps,
                lastEventAtMs = now,
            )
        }
    }

    override fun recordMotion(deviationMps2: Float) {
        if (!_state.value.enabled) return
        val value = deviationMps2.coerceAtLeast(0f)
        latestMotion = value
        val elapsed = elapsedRealtime()
        val motionEvent =
            synchronized(metricsLock) {
                if (motionWindowStartedAt == NO_MOTION_WINDOW) {
                    motionWindowStartedAt = elapsed
                    motionWindowMax = value
                    null
                } else {
                    motionWindowMax = max(motionWindowMax, value)
                    if (elapsed - motionWindowStartedAt >= MOTION_LOG_INTERVAL_MS) {
                        val event =
                            StepDebugEvent(
                                timestampMs = clock.now().toEpochMilli(),
                                kind = StepDebugEventKind.MOTION,
                                raw = null,
                                delta = 0,
                                todaySteps = _state.value.todaySteps,
                                motion = motionWindowMax,
                            )
                        motionWindowStartedAt = elapsed
                        motionWindowMax = value
                        event
                    } else {
                        null
                    }
                }
            }
        if (motionEvent != null) {
            enqueue(motionEvent)
            _state.update { current ->
                current.copy(
                    eventsCount = current.eventsCount + 1,
                    motionEvents = current.motionEvents + 1,
                    lastEventAtMs = motionEvent.timestampMs,
                )
            }
        }
    }

    override suspend fun setEnabled(enabled: Boolean): Result<Unit> =
        storageCall("set debug mode to $enabled") {
            if (_state.value.enabled == enabled) return@storageCall
            val now = clock.now().toEpochMilli()
            withContext(ioDispatcher) {
                fileMutex.withLock {
                    if (!directory.exists()) directory.mkdirs()
                    if (enabled) {
                        eventsFile.writeText("")
                        enabledFile.writeText(ENABLED_VALUE)
                        drainQueuedEvents()
                        resetMetrics()
                        _state.value = StepDebugState(enabled = true, loaded = true, startedAtMs = now)
                    } else {
                        enabledFile.writeText(DISABLED_VALUE)
                        _state.update { it.copy(enabled = false) }
                    }
                }
            }
        }

    override suspend fun clear(): Result<Unit> =
        storageCall("clear step debug data") {
            val wasEnabled = _state.value.enabled
            val now = clock.now().toEpochMilli()
            withContext(ioDispatcher) {
                fileMutex.withLock {
                    if (!directory.exists()) directory.mkdirs()
                    eventsFile.writeText("")
                    drainQueuedEvents()
                    resetMetrics()
                    _state.value =
                        StepDebugState(
                            enabled = wasEnabled,
                            loaded = true,
                            startedAtMs = if (wasEnabled) now else null,
                        )
                }
            }
        }

    override suspend fun recentEvents(limit: Int): List<StepDebugEvent> =
        withContext(ioDispatcher) {
            fileMutex.withLock {
                readEventsLocked().takeLast(limit.coerceAtLeast(0))
            }
        }

    override fun suggestedExportFileName(): String = "stopokhod-step-debug-${clock.today()}.csv"

    override suspend fun exportCsv(documentUri: String): Result<Int> =
        storageCall("export step debug report") {
            withContext(ioDispatcher) {
                fileMutex.withLock {
                    val loaded = readEventsLocked()
                    val stream =
                        resolver.openOutputStream(documentUri.toUri(), "wt")
                            ?: throw IOException("Cannot open the selected document for writing")
                    stream.bufferedWriter(Charsets.UTF_8).use { writer ->
                        writer.write(HEADER)
                        writer.newLine()
                        loaded.forEach { event ->
                            writer.write(event.toCsvLine())
                            writer.newLine()
                        }
                    }
                    loaded.size
                }
            }
        }

    private fun enqueue(event: StepDebugEvent) {
        events.trySend(event)
    }

    private fun drainQueuedEvents() {
        while (events.tryReceive().isSuccess) {
            // Drop events from the previous session; the timestamp filter also protects the writer.
        }
    }

    private fun resetMetrics() {
        synchronized(metricsLock) {
            lastRaw = null
            latestMotion = null
            motionWindowStartedAt = NO_MOTION_WINDOW
            motionWindowMax = 0f
        }
    }

    private suspend fun writerLoop() {
        for (event in events) {
            val sessionStart = _state.value.startedAtMs
            if (sessionStart != null && event.timestampMs < sessionStart) continue
            withContext(ioDispatcher) {
                fileMutex.withLock { appendLocked(event) }
            }
        }
    }

    private fun appendLocked(event: StepDebugEvent) {
        try {
            if (!directory.exists()) directory.mkdirs()
            val needsHeader = !eventsFile.exists() || eventsFile.length() == 0L
            eventsFile.appendText(
                buildString {
                    if (needsHeader) {
                        append(HEADER)
                        append('\n')
                    }
                    append(event.toCsvLine())
                    append('\n')
                },
            )
            if (eventsFile.length() > MAX_FILE_BYTES) trimLocked()
        } catch (e: IOException) {
            Log.e(TAG, "Cannot append step debug event", e)
        }
    }

    private fun trimLocked() {
        try {
            val body = eventsFile.readLines().drop(1).takeLast(MAX_EVENTS / 2)
            eventsFile.writeText(
                buildString {
                    append(HEADER)
                    append('\n')
                    body.forEach {
                        append(it)
                        append('\n')
                    }
                },
            )
        } catch (e: IOException) {
            Log.e(TAG, "Cannot trim the step debug report", e)
        }
    }

    private suspend fun load() {
        withContext(ioDispatcher) {
            fileMutex.withLock {
                val enabled = readEnabledLocked()
                val loaded = readEventsLocked()
                synchronized(metricsLock) {
                    lastRaw = loaded.lastOrNull { it.kind == StepDebugEventKind.RAW_COUNTER }?.raw
                    motionWindowStartedAt = NO_MOTION_WINDOW
                    motionWindowMax = 0f
                }
                _state.value = buildState(loaded, enabled)
            }
        }
    }

    private fun readEnabledLocked(): Boolean =
        try {
            enabledFile.exists() && enabledFile.readText().trim() == ENABLED_VALUE
        } catch (e: IOException) {
            Log.e(TAG, "Cannot read the step debug switch; keeping it off", e)
            false
        }

    private fun readEventsLocked(): List<StepDebugEvent> =
        try {
            if (!eventsFile.exists()) {
                emptyList()
            } else {
                eventsFile.readLines().drop(1).mapNotNull(::parseEvent)
            }
        } catch (e: IOException) {
            Log.e(TAG, "Cannot read the step debug report", e)
            emptyList()
        }

    private fun parseEvent(line: String): StepDebugEvent? {
        if (line.isBlank()) return null
        val parts = line.split(',')
        if (parts.size < COLUMN_COUNT) {
            Log.w(TAG, "Ignoring malformed step debug line")
            return null
        }
        return try {
            StepDebugEvent(
                timestampMs = parts[0].toLong(),
                kind = StepDebugEventKind.valueOf(parts[1]),
                raw = parts[2].takeIf { it.isNotEmpty() }?.toFloat(),
                delta = parts[3].toInt(),
                todaySteps = parts[4].toInt(),
                motion = parts[5].takeIf { it.isNotEmpty() }?.toFloat(),
            )
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Ignoring malformed step debug line", e)
            null
        }
    }

    private fun buildState(
        events: List<StepDebugEvent>,
        enabled: Boolean,
    ): StepDebugState {
        val rawEvents = events.filter { it.kind == StepDebugEventKind.RAW_COUNTER }
        return StepDebugState(
            enabled = enabled,
            loaded = true,
            startedAtMs = events.firstOrNull()?.timestampMs,
            eventsCount = events.size,
            stepsAdded = events.sumOf { it.delta },
            stationarySteps =
                events
                    .filter { it.kind != StepDebugEventKind.MOTION && isQuiet(it.motion) }
                    .sumOf { it.delta },
            motionEvents = events.count { it.kind == StepDebugEventKind.MOTION },
            rawStart = rawEvents.firstOrNull()?.raw,
            rawLast = rawEvents.lastOrNull()?.raw,
            todaySteps = events.lastOrNull { it.kind != StepDebugEventKind.MOTION }?.todaySteps ?: 0,
            lastEventAtMs = events.lastOrNull()?.timestampMs,
        )
    }

    private suspend fun <T> storageCall(
        context: String,
        block: suspend () -> T,
    ): Result<T> =
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cannot $context", e)
            Result.failure(e)
        }

    private fun StepDebugEvent.toCsvLine(): String =
        listOf(
            timestampMs.toString(),
            kind.name,
            raw?.toString().orEmpty(),
            delta.toString(),
            todaySteps.toString(),
            motion?.toString().orEmpty(),
        ).joinToString(",")

    private fun isQuiet(motion: Float?): Boolean = motion != null && motion <= StepDebugEvent.QUIET_MOTION_DEVIATION

    private companion object {
        const val TAG = "StepDebugStore"
        const val DIR_NAME = "step-debug"
        const val ENABLED_FILE = "enabled"
        const val EVENTS_FILE = "events.csv"
        const val ENABLED_VALUE = "1"
        const val DISABLED_VALUE = "0"
        const val HEADER = "timestamp_ms,kind,raw,delta,today_steps,motion"
        const val COLUMN_COUNT = 6
        const val MOTION_LOG_INTERVAL_MS = 60_000L
        const val NO_MOTION_WINDOW = -1L
        const val MAX_FILE_BYTES = 1_000_000L
        const val MAX_EVENTS = 20_000
    }
}
