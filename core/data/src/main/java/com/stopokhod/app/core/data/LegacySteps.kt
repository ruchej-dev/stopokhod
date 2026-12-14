package com.stopokhod.app.core.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.StepCounter
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * Read-only view of the pre-Room step storage.
 *
 * History used to be a packed string in `SharedPreferences`; it is imported into Room once
 * ([StepHistoryImporter]) and the old file is never written again (docs/AUDIT.md B14, B15).
 */
internal interface LegacySteps {
    /** Current contents of the legacy store, or null when the store is empty. */
    fun snapshot(): Snapshot?

    /** Deletes the legacy preferences file. Idempotent. */
    fun clear()

    data class Snapshot(
        /** Days that had already been closed before the migration. */
        val history: Map<LocalDate, Int>,
        /** Day stored as "today" by the legacy implementation, or null. */
        val today: LocalDate?,
        val todaySteps: Int,
        /** Last raw cumulative-counter value, or null when it was never stored. */
        val lastRaw: Float?,
    )
}

/** Reads the legacy `step_store` preferences file. Never writes to it. */
internal class SharedPreferencesLegacySteps(
    context: Context,
) : LegacySteps {
    private val appContext = context.applicationContext

    private val prefs: SharedPreferences
        get() = appContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    override fun clear() {
        appContext.deleteSharedPreferences(FILE_NAME)
    }

    override fun snapshot(): LegacySteps.Snapshot? {
        val history = LegacyHistoryParser.parse(prefs.getString(KEY_HISTORY, null))
        val today =
            prefs
                .getString(KEY_DAY, null)
                ?.let(::parseDate)
        val todaySteps = prefs.getInt(KEY_TODAY, 0).coerceAtLeast(0)
        val lastRaw = prefs.getFloat(KEY_LAST_RAW, StepCounter.NO_RAW).takeIf { it >= 0f }

        if (history.isEmpty() && today == null && todaySteps == 0) return null

        return LegacySteps.Snapshot(
            history = history,
            today = today,
            todaySteps = todaySteps,
            lastRaw = lastRaw,
        )
    }

    private fun parseDate(raw: String): LocalDate? =
        try {
            LocalDate.parse(raw)
        } catch (e: DateTimeParseException) {
            Log.w(TAG, "Ignoring invalid legacy day key: $raw", e)
            null
        }

    private companion object {
        const val TAG = "LegacySteps"
        const val FILE_NAME = "step_store"
        const val KEY_DAY = "day"
        const val KEY_TODAY = "today_steps"
        const val KEY_LAST_RAW = "last_raw"
        const val KEY_HISTORY = "history"
    }
}

/** Parses the legacy packed history (`yyyy-MM-dd:steps;yyyy-MM-dd:steps`). */
object LegacyHistoryParser {
    private const val TAG = "LegacyHistoryParser"
    private const val ENTRY_SEPARATOR = ';'
    private const val FIELD_SEPARATOR = ':'

    fun parse(raw: String?): Map<LocalDate, Int> {
        if (raw.isNullOrBlank()) return emptyMap()

        return raw
            .split(ENTRY_SEPARATOR)
            .mapNotNull { entry -> parseEntry(entry) }
            .toMap()
    }

    private fun parseEntry(entry: String): Pair<LocalDate, Int>? {
        val parts = entry.split(FIELD_SEPARATOR)
        if (parts.size != 2) {
            Log.w(TAG, "Skipping malformed legacy history entry: $entry")
            return null
        }
        val date =
            try {
                LocalDate.parse(parts[0])
            } catch (e: DateTimeParseException) {
                Log.w(TAG, "Skipping legacy history entry with an invalid date: $entry", e)
                return null
            }
        val steps = parts[1].toIntOrNull()
        if (steps == null || steps < 0) {
            Log.w(TAG, "Skipping legacy history entry with invalid steps: $entry")
            return null
        }
        return date to steps
    }
}
