package com.stopokhod.app.data

import com.stopokhod.app.data.local.MetaDao
import com.stopokhod.app.data.local.StepDayDao
import com.stopokhod.app.data.local.StepDayStore
import com.stopokhod.app.data.local.toStepDay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Single owner of today's steps and of the per-day history (docs/REFACTOR_PLAN.md R2.1).
 *
 * Responsibility split:
 *  - arithmetic and day boundaries live in [StepCounter] (pure, unit-tested);
 *  - persistence lives in [StepDayStore] / Room; one row per day, ISO dates as keys;
 *  - this class keeps today's value in memory so sensor callbacks never touch the disk and the UI
 *    sees an immediate update, then writes asynchronously through [persistSignal].
 *
 * Sensor callbacks arrive on the service's sensor thread, so all in-memory state is guarded by
 * [lock] and every persistence flush reads a consistent snapshot under the same lock.
 */
class StepRepository(
    dao: StepDayDao,
    metaDao: MetaDao,
    private val clock: Clock,
    private val scope: CoroutineScope,
    legacy: LegacySteps? = null,
) {
    private val counter = StepCounter()
    private val importer = legacy?.let { StepHistoryImporter(dao, metaDao, it, clock) }
    private val store = StepDayStore(dao, metaDao, clock, retentionDays = RETENTION_DAYS)

    private val lock = Any()
    private var day: LocalDate? = null
    private var steps: Int = 0
    private var lastRaw: Float = StepCounter.NO_RAW
    private val closedDays = ArrayDeque<StepDay>()

    /**
     * False until [initialize] has read the persisted state. Writes are suppressed meanwhile so an
     * early sensor event cannot overwrite the stored row with a lower count.
     */
    @Volatile
    private var loaded = false

    private val _todaySteps = MutableStateFlow(0)
    val todaySteps: StateFlow<Int> = _todaySteps.asStateFlow()

    private val _activeSource = MutableStateFlow(StepSourceType.NONE)
    val activeSource: StateFlow<StepSourceType> = _activeSource.asStateFlow()

    /** Persisted history; today's live value is exposed separately through [todaySteps]. */
    val history: StateFlow<Map<LocalDate, Int>> =
        dao
            .observeAll()
            .map { rows -> rows.mapNotNull { it.toStepDay() }.associate { it.date to it.steps } }
            .stateIn(scope, SharingStarted.WhileSubscribed(HISTORY_STOP_TIMEOUT_MS), emptyMap())

    private val persistSignal = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch {
            for (signal in persistSignal) persistPending()
        }
    }

    fun setActiveSource(source: StepSourceType) {
        _activeSource.value = source
    }

    /**
     * Loads persisted state: one-time legacy import, gap days, today's step count and the raw
     * counter baseline. Call once when the process starts.
     */
    fun initialize() {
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
    fun syncDay() {
        update { state -> counter.onDayChange(state, clock.today()) }
    }

    /** Daily step counter event (`TYPE_STEP_COUNTER`); returns today's step count. */
    fun onRawCounter(
        raw: Float,
        sensitivity: Int = Sensitivity.DEFAULT,
    ): Int =
        update { state ->
            counter.onRaw(state, raw, clock.today(), Sensitivity.maxDelta(sensitivity))
        }

    /** A ready number of steps from the step detector or the accelerometer. */
    fun addSteps(
        delta: Int,
        sensitivity: Int = Sensitivity.DEFAULT,
    ): Int =
        update { state ->
            counter.onDelta(
                state = state,
                delta = delta,
                day = clock.today(),
                maxDelta = Sensitivity.maxDelta(sensitivity).toInt(),
            )
        }

    /**
     * Resets today's counter. The previous day is closed first so that resetting after midnight
     * cannot overwrite yesterday's result in the history (docs/AUDIT.md B17).
     */
    fun resetToday() {
        syncDay()
        synchronized(lock) {
            steps = 0
            _todaySteps.value = 0
        }
        signalPersist()
    }

    private fun update(transform: (StepCounter.State) -> StepCounter.Update): Int {
        val result: Int
        synchronized(lock) {
            val update = transform(currentStateLocked())
            applyLocked(update)
            result = update.state.steps
        }
        signalPersist()
        return result
    }

    private fun currentStateLocked() = StepCounter.State(day = day, steps = steps, lastRaw = lastRaw)

    private fun applyLocked(update: StepCounter.Update) {
        val newDay = update.state.day
        val closedDay = update.closedDay
        if (closedDay != null && newDay != null) {
            enqueueClosedDays(closedDay, update.closedSteps, newDay)
        }

        day = newDay
        steps = update.state.steps
        lastRaw = update.state.lastRaw
        _todaySteps.value = steps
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
            if (day != null && day != today) return
            day = today
            steps = maxOf(steps, restored.steps)
            if (lastRaw == StepCounter.NO_RAW) {
                lastRaw = restored.lastRaw ?: StepCounter.NO_RAW
            }
            _todaySteps.value = steps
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

    private suspend fun persistPending() {
        // Nothing is written before the persisted state is read, otherwise an early sensor event
        // could overwrite the stored row with a lower count.
        if (!loaded) return

        val pendingClosed: List<StepDay>
        val today: StepDay?
        val raw: Float
        synchronized(lock) {
            pendingClosed = closedDays.toList()
            closedDays.clear()
            val currentDay = day
            today = currentDay?.let { StepDay(it, steps) }
            raw = lastRaw
        }
        if (today == null) return

        val saved = store.persist(closed = pendingClosed, today = today, lastRaw = raw)
        if (!saved) {
            // Put the closed days back: they are the only data that would be lost forever.
            synchronized(lock) {
                pendingClosed.asReversed().forEach { closedDays.addFirst(it) }
            }
        }
    }

    private companion object {
        const val HISTORY_STOP_TIMEOUT_MS = 5_000L
        const val RETENTION_DAYS = 365L
        const val MAX_GAP_DAYS = RETENTION_DAYS.toInt()
    }
}
