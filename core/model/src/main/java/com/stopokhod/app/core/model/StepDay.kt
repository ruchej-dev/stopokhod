package com.stopokhod.app.core.model

import java.time.LocalDate

/**
 * Steps recorded for one calendar day.
 *
 * The date is a [LocalDate] because a day is a calendar concept, not a string: parsing and
 * formatting belong to the storage and UI layers respectively (docs/AUDIT.md A9).
 */
data class StepDay(
    val date: LocalDate,
    val steps: Int,
) {
    init {
        require(steps >= 0) { "steps must not be negative: $steps" }
    }
}
