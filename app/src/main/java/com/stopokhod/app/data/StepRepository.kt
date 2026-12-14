package com.stopokhod.app.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Stores today's steps and the per-day history.
 *
 * All arithmetic lives in [StepCounter]; this class only persists results and owns the day
 * boundary. [syncDay] must be called when the app learns that the date changed without a sensor
 * event (app start, midnight broadcast, time zone change) — see docs/AUDIT.md P0-3.
 */
class StepRepository(
    context: Context,
    private val clock: Clock = SystemClock(),
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("step_store", Context.MODE_PRIVATE)

    private val counter = StepCounter()

    private val _todaySteps =
        MutableStateFlow(
            if (prefs.getString(KEY_DAY, null) == today()) prefs.getInt(KEY_TODAY, 0) else 0,
        )
    val todaySteps: StateFlow<Int> = _todaySteps.asStateFlow()

    private val _history = MutableStateFlow(readHistory())
    val history: StateFlow<Map<String, Int>> = _history.asStateFlow()

    private val _activeSource = MutableStateFlow(StepSourceType.NONE)
    val activeSource: StateFlow<StepSourceType> = _activeSource.asStateFlow()

    fun setActiveSource(source: StepSourceType) {
        _activeSource.value = source
    }

    /**
     * Closes the stored day if it is not today and starts a fresh day.
     *
     * Safe to call often: it is a no-op unless the date actually changed.
     */
    @Synchronized
    fun syncDay() {
        val state = currentState()
        if (state.day == today()) return
        applyUpdate(counter.onDayChange(state, today()))
    }

    /**
     * Daily step counter event (`TYPE_STEP_COUNTER`).
     */
    @Synchronized
    fun onRawCounter(
        raw: Float,
        sensitivity: Int = Sensitivity.DEFAULT,
    ): Int = applyUpdate(counter.onRaw(currentState(), raw, today(), Sensitivity.maxDelta(sensitivity)))

    /**
     * A ready number of steps from the step detector or the accelerometer.
     */
    @Synchronized
    fun addSteps(
        delta: Int,
        sensitivity: Int = Sensitivity.DEFAULT,
    ): Int =
        applyUpdate(
            counter.onDelta(
                state = currentState(),
                delta = delta,
                day = today(),
                maxDelta = Sensitivity.maxDelta(sensitivity).toInt(),
            ),
        )

    /**
     * Resets today's counter. The previous day is closed first so that resetting after midnight
     * cannot overwrite yesterday's result in the history (docs/AUDIT.md B17).
     */
    @Synchronized
    fun resetToday() {
        syncDay()
        prefs.edit().putInt(KEY_TODAY, 0).apply()
        _todaySteps.value = 0
    }

    private fun applyUpdate(update: StepCounter.Update): Int {
        update.closedDay?.let { closedDay ->
            val history = readHistory().toMutableMap()
            history[closedDay] = update.closedSteps
            writeHistory(history)
            _history.value = history
        }

        prefs
            .edit()
            .putString(KEY_DAY, update.state.day)
            .putFloat(KEY_LAST_RAW, update.state.lastRaw)
            .putInt(KEY_TODAY, update.state.steps)
            .apply()

        _todaySteps.value = update.state.steps
        return update.state.steps
    }

    private fun currentState() =
        StepCounter.State(
            day = prefs.getString(KEY_DAY, null),
            steps = prefs.getInt(KEY_TODAY, 0),
            lastRaw = prefs.getFloat(KEY_LAST_RAW, -1f),
        )

    private fun readHistory(): Map<String, Int> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyMap()
        return raw
            .split(';')
            .mapNotNull { entry ->
                val parts = entry.split(':')
                val steps = parts.getOrNull(1)?.toIntOrNull()
                if (parts.size != 2 || steps == null) {
                    Log.w(TAG, "Skipping malformed history entry: $entry")
                    return@mapNotNull null
                }
                parts[0] to steps
            }.toMap()
    }

    private fun writeHistory(history: Map<String, Int>) {
        val packed =
            history.entries
                .sortedBy { it.key }
                .takeLast(90)
                .joinToString(";") { "${it.key}:${it.value}" }
        prefs.edit().putString(KEY_HISTORY, packed).apply()
    }

    private fun today(): String = clock.today().toString()

    private companion object {
        const val TAG = "StepRepository"
        const val KEY_DAY = "day"
        const val KEY_TODAY = "today_steps"
        const val KEY_LAST_RAW = "last_raw"
        const val KEY_HISTORY = "history"
    }
}
