package com.stopokhod.app.core.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One row per local calendar day.
 *
 * [date] is an ISO-8601 `LocalDate` (`yyyy-MM-dd`) in the device time zone at write time:
 * sortable, timezone-free and stable as a primary key.
 */
@Entity(tableName = "steps_day")
internal data class StepDayEntity(
    @PrimaryKey val date: String,
    val steps: Int,
    val updatedAtEpochMs: Long,
)
