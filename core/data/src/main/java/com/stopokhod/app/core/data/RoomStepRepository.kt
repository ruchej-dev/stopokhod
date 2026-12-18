package com.stopokhod.app.core.data

import android.os.SystemClock
import com.stopokhod.app.core.data.local.MetaDao
import com.stopokhod.app.core.data.local.StepDayDao
import com.stopokhod.app.core.data.local.StepDayStore
import com.stopokhod.app.core.data.local.toStepDay
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepCounter
import com.stopokhod.app.core.model.StepDay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/**
 * Single owner of today's steps and of the per-day history (docs/REFACTOR_PLAN.md R2.1, R2.6).
 *
 * Responsibility split:
 *  - arithmetic and day boundaries live in [StepCounter] (pure, unit-tested);
 *  - persistence lives in [StepDayStore] / Room; one row per day, ISO dates as keys;
 *  - this class owns exactly one copy of the live counter: [today] is both the value the UI
 *    observes and the value the sensor path mutates. There is no mirrored `steps` field, no
 *    counter state object and no preferences copy to keep in sync (docs/AUDIT.md O2, A9).
 *
 * Sensor callbacks arrive on the service's sensor thread, so the live value is mutated under
 * [lock]; persistence then reads a consistent snapshot under the same lock and writes it
 * asynchronously, so no callback ever waits for the disk.
 */
class RoomStepRepository
    internal constructor(
        dao: StepDayDao,
        metaDao: MetaDao,
        private val clock: Clock,
        private val scope: CoroutineScope,
        legacy: LegacySteps? = null,
        private val elapsedRealtime: () -> Long = SystemClock::elapsedRealtime,
    ) : StepRepository {
        private val counter = StepCounter()
        private val importer = legacy?.let { StepHistoryImporter(dao, metaDao, it, clock) }
        private val store = StepDayStore(dao, metaDao, clock, retentionDays = RETENTION_DAYS)

        private val lock = Any()

        /** Serializes disk writes with the "delete all data" wipe. */
        private val persistMutex = Mutex()

        /**
         * Today's row, the only live copy of the counter state.
         *
         * The date is known at construction: "today" is a calendar fact from the injected [Clock], not
         * something that has to wait for a sensor event or for the database read.
         */
        private val _today = MutableStateFlow(StepDay(date = clock.today(), steps = 0))
        override val today: StateFlow<StepDay> = _today.asStateFlow()

        /** Raw baseline of the cumulative counter, or [StepCounter.NO_RAW] when there is none yet. */
        private var lastRaw: Float = StepCounter.NO_RAW

        /** Monotonic time of [lastRaw], used for rate limiting and reboot detection. */
        private var lastRawAtMs: Long = StepCounter.NO_TIME

        /** Days closed since the last successful write; the only data that must never be dropped. */
        private val closedDays = ArrayDeque<StepDay>()

        /**
         * False until [initialize] has read the persisted state. Writes are suppressed meanwhile so an
         * early sensor event cannot overwrite the stored row with a lower count.
         */
        @Volatile
        private var loaded = false

        /** Last snapshot that was written successfully: an unchanged snapshot is not written again. */
        private var lastWritten: Snapshot? = null

        /**
         * Persisted history in chronological order.
         *
         * Today's live value is exposed separately through [today]: the row on disk lags it by at most
         * one flush. Domain objects only — the UI and the use cases never see storage keys
         * (docs/AUDIT.md A9).
         */
        override val history: StateFlow<List<StepDay>> =
            dao
                .observeAll()
                .map { rows -> rows.mapNotNull { it.toStepDay() } }
                .stateIn(scope, SharingStarted.WhileSubscribed(HISTORY_STOP_TIMEOUT_MS), emptyList())

        private val persistSignal = Channel<Unit>(Channel.CONFLATED)

        init {
            scope.launch {
                for (signal in persistSignal) persistPending()
            }
        }

        /**
         * Loads persisted state: one-time legacy import, gap days, today's step count and the raw
         * counter baseline. Call once when the process starts.
         */
        override fun initialize() {
            scope.launch {
                importer?.importIfNeeded()
                store.fillGapDays()
                applyRestored(store.restoreToday())
                loaded = true
                // Sensor events may have arrived before the read finished: persist them now.
                signalPersist()
                store.trimOldDays()
            }
        }

        /**
         * Closes the stored day if it is not today and starts a fresh day.
         *
         * Safe to call often: it is a no-op unless the date actually changed. Closing happens in
         * memory here; the row is written by [persistPending].
         */
        override fun syncDay() {
            update { state -> counter.onDayChange(state, clock.today()) }
        }

        /** Daily step counter event (`TYPE_STEP_COUNTER`); returns today's step count. */
        override fun onRawCounter(
            raw: Float,
            sensitivity: Sensitivity,
        ): Int =
            update { state ->
                counter.onRaw(
                    state = state,
                    raw = raw,
                    day = clock.today(),
                    maxDelta = sensitivity.maxDelta(),
                    elapsedRealtimeMs = elapsedRealtime(),
                )
            }

        /** A ready number of steps from the step detector or the accelerometer. */
        override fun addSteps(
            delta: Int,
            sensitivity: Sensitivity,
        ): Int =
            update { state ->
                counter.onDelta(
                    state = state,
                    delta = delta,
                    day = clock.today(),
                    maxDelta = sensitivity.maxDelta(),
                )
            }

        /**
         * Replaces today's count with a manually entered value. The previous day is closed first so
         * that editing after midnight cannot overwrite yesterday's result in the history
         * (docs/AUDIT.md B17). [lastRaw] stays untouched: the next cumulative counter event adds only
         * the delta since the previous event, so the corrected value is not overwritten by a jump.
         */
        override fun setTodaySteps(steps: Int) {
            syncDay()
            val safeSteps = steps.coerceIn(0, StepDay.MAX_STEPS_PER_DAY)
            synchronized(lock) {
                _today.value = _today.value.copy(steps = safeSteps)
            }
            signalPersist()
        }

        /**
         * Sets one day's step count: today's live counter changes immediately, a past day is
         * written straight to the store under the same lock as the periodic writer.
         */
        override suspend fun setDaySteps(
            date: LocalDate,
            steps: Int,
        ): Result<Unit> {
            val today = clock.today()
            if (date.isAfter(today)) {
                return Result.failure(IllegalArgumentException("Cannot set steps for a future day: $date"))
            }
            val safeSteps = steps.coerceIn(0, StepDay.MAX_STEPS_PER_DAY)
            val isToday = date == today
            if (isToday) {
                syncDay()
                synchronized(lock) {
                    _today.value = _today.value.copy(steps = safeSteps)
                }
            }
            return persistMutex.withLock {
                if (isToday) {
                    val pending: Snapshot
                    synchronized(lock) {
                        pending = Snapshot(today = _today.value, lastRaw = lastRaw, lastRawAtMs = lastRawAtMs)
                    }
                    val saved =
                        store.persist(
                            closed = emptyList(),
                            today = pending.today,
                            lastRaw = pending.lastRaw,
                            lastRawAtMs = pending.lastRawAtMs,
                        )
                    if (saved) {
                        synchronized(lock) { lastWritten = pending }
                        Result.success(Unit)
                    } else {
                        Result.failure(IllegalStateException("Cannot save steps for $date"))
                    }
                } else {
                    val saved = store.writeDays(listOf(StepDay(date, safeSteps)))
                    if (saved) {
                        Result.success(Unit)
                    } else {
                        Result.failure(IllegalStateException("Cannot save steps for $date"))
                    }
                }
            }
        }

        /** Overwrites stored rows for imported days; today's live counter follows an imported today. */
        override suspend fun importDays(days: List<StepDay>): Result<Int> {
            if (days.isEmpty()) return Result.success(0)
            val today = clock.today()
            val future = days.firstOrNull { it.date.isAfter(today) }
            if (future != null) {
                return Result.failure(IllegalArgumentException("Cannot import a future day: ${future.date}"))
            }
            val clamped =
                days
                    .associate { it.date to it.steps.coerceIn(0, StepDay.MAX_STEPS_PER_DAY) }
                    .map { StepDay(it.key, it.value) }
                    .sortedBy { it.date }
            val todayRow = clamped.firstOrNull { it.date == today }
            if (todayRow != null) {
                syncDay()
                synchronized(lock) {
                    _today.value = _today.value.copy(steps = todayRow.steps)
                }
            }
            return persistMutex.withLock {
                val saved = store.writeDays(clamped)
                if (!saved) {
                    return@withLock Result.failure(IllegalStateException("Cannot import ${clamped.size} days"))
                }
                if (todayRow != null) {
                    synchronized(lock) {
                        lastWritten = Snapshot(today = _today.value, lastRaw = lastRaw, lastRawAtMs = lastRawAtMs)
                    }
                }
                Result.success(clamped.size)
            }
        }

        /**
         * Deletes the whole history and resets the live counter to a clean day.
         *
         * The wipe runs under the writer mutex, then the "already written" snapshot is set to the
         * clean state so a pending conflated signal cannot resurrect deleted rows.
         */
        override suspend fun deleteAll(): Result<Unit> {
            synchronized(lock) {
                closedDays.clear()
                _today.value = StepDay(date = clock.today(), steps = 0)
                lastRaw = StepCounter.NO_RAW
                lastRawAtMs = StepCounter.NO_TIME
            }
            return persistMutex.withLock {
                val cleared = store.clearAll()
                if (cleared) {
                    synchronized(lock) {
                        lastWritten = Snapshot(today = _today.value, lastRaw = lastRaw, lastRawAtMs = lastRawAtMs)
                    }
                    Result.success(Unit)
                } else {
                    Result.failure(IllegalStateException("Cannot clear the step storage"))
                }
            }
        }

        private fun update(transform: (StepCounter.State) -> StepCounter.Update): Int {
            val steps: Int
            synchronized(lock) {
                val current = _today.value
                val update = transform(current.toCounterState())
                applyLocked(update)
                steps = update.state.steps
            }
            signalPersist()
            return steps
        }

        private fun applyLocked(update: StepCounter.Update) {
            // The repository always knows its day, so the counter cannot return an unset one.
            val newDay = update.state.day ?: return
            val closedDay = update.closedDay
            if (closedDay != null) {
                enqueueClosedDays(closedDay, update.closedSteps, newDay)
            }

            lastRaw = update.state.lastRaw
            lastRawAtMs = update.state.lastRawAtMs
            _today.value = StepDay(date = newDay, steps = update.state.steps)
        }

        /**
         * Raw baseline and today's count survive process death; the rest comes from Room.
         *
         * Sensor events may have arrived before the first read finished: the count is never lowered
         * and the fresher baseline observed in this process wins.
         */
        private fun applyRestored(restored: StepDayStore.Restored) {
            val today = clock.today()
            synchronized(lock) {
                val current = _today.value
                // A sensor event already rolled the counter over to another day: its value is fresher.
                if (current.date != today) return
                if (restored.steps > current.steps) {
                    _today.value = current.copy(steps = restored.steps)
                }
                if (lastRaw == StepCounter.NO_RAW) {
                    lastRaw = restored.lastRaw ?: StepCounter.NO_RAW
                    lastRawAtMs =
                        if (lastRaw >= 0f) {
                            restored.lastRawAtMs ?: StepCounter.NO_TIME
                        } else {
                            StepCounter.NO_TIME
                        }
                }
            }
        }

        /** Queues the closed day plus explicit zero rows for days without any data (B15). */
        private fun enqueueClosedDays(
            closed: LocalDate,
            closedSteps: Int,
            today: LocalDate,
        ) {
            closedDays.addLast(StepDay(closed, closedSteps))
            var date = closed.plusDays(1)
            var filled = 0
            while (date.isBefore(today) && filled < MAX_GAP_DAYS) {
                closedDays.addLast(StepDay(date, 0))
                date = date.plusDays(1)
                filled++
            }
        }

        private fun signalPersist() {
            persistSignal.trySend(Unit)
        }

        /**
         * Writes the pending snapshot.
         *
         * The write is idempotent by construction: it stores the whole live value, never a delta, and a
         * snapshot identical to the last written one is skipped. A conflated signal therefore cannot
         * lose counts — the writer always reads the latest value — and cannot double them either.
         */
        private suspend fun persistPending() {
            persistMutex.withLock {
                // Nothing is written before the persisted state is read, otherwise an early sensor
                // event could overwrite the stored row with a lower count.
                if (!loaded) return@withLock

                val pending: PendingWrite
                synchronized(lock) {
                    pending =
                        PendingWrite(
                            closed = closedDays.toList(),
                            today = _today.value,
                            lastRaw = lastRaw,
                            lastRawAtMs = lastRawAtMs,
                        )
                    closedDays.clear()
                }

                val snapshot =
                    Snapshot(today = pending.today, lastRaw = pending.lastRaw, lastRawAtMs = pending.lastRawAtMs)
                if (pending.closed.isEmpty() && snapshot == lastWritten) return@withLock

                val saved =
                    store.persist(
                        closed = pending.closed,
                        today = pending.today,
                        lastRaw = pending.lastRaw,
                        lastRawAtMs = pending.lastRawAtMs,
                    )
                if (saved) {
                    lastWritten = snapshot
                } else {
                    // Put the closed days back: they are the only data that would be lost forever.
                    synchronized(lock) {
                        pending.closed.asReversed().forEach { closedDays.addFirst(it) }
                    }
                }
            }
        }

        private fun StepDay.toCounterState() =
            StepCounter.State(day = date, steps = steps, lastRaw = lastRaw, lastRawAtMs = lastRawAtMs)

        /** What has to be written in one go; compared to detect no-op writes. */
        private data class PendingWrite(
            val closed: List<StepDay>,
            val today: StepDay,
            val lastRaw: Float,
            val lastRawAtMs: Long,
        )

        /** The part of [PendingWrite] that survives a successful write as "already on disk". */
        private data class Snapshot(
            val today: StepDay,
            val lastRaw: Float,
            val lastRawAtMs: Long,
        )

        private companion object {
            const val HISTORY_STOP_TIMEOUT_MS = 5_000L
            const val RETENTION_DAYS = 365L
            const val MAX_GAP_DAYS = RETENTION_DAYS.toInt()
        }
    }
