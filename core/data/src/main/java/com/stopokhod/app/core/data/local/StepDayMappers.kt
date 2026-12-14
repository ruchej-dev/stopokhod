package com.stopokhod.app.core.data.local

import android.util.Log
import com.stopokhod.app.core.model.StepDay
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException

private const val TAG = "StepDayMappers"

/** ISO-8601 date, the only accepted primary-key format (`yyyy-MM-dd`). */
internal fun LocalDate.toStorageKey(): String = toString()

/**
 * Maps a stored row to the domain model.
 *
 * Returns null for a row whose key is not an ISO date: such a row cannot be attributed to a day,
 * so it is reported and skipped instead of failing the whole history (docs/AUDIT.md L2).
 */
internal fun StepDayEntity.toStepDay(): StepDay? {
    val date =
        try {
            LocalDate.parse(date)
        } catch (e: DateTimeParseException) {
            Log.w(TAG, "Skipping steps_day row with an invalid date key: $date", e)
            return null
        }
    if (steps < 0) {
        Log.w(TAG, "Skipping steps_day row with negative steps: date=$date steps=$steps")
        return null
    }
    return StepDay(date = date, steps = steps)
}

internal fun StepDay.toEntity(now: Instant): StepDayEntity =
    StepDayEntity(
        date = date.toStorageKey(),
        steps = steps,
        updatedAtEpochMs = now.toEpochMilli(),
    )
