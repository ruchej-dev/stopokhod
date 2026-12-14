package com.stopokhod.app.data

import java.time.LocalDate
import java.time.ZoneId

/**
 * Source of the current date.
 *
 * Injected everywhere a "day" is derived so that day rollover logic is testable and independent
 * of the system clock. Implementations must be cheap and thread-safe.
 */
fun interface Clock {
    fun today(): LocalDate
}

/** Production clock: the user's current local date in the device time zone. */
class SystemClock(
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) : Clock {
    override fun today(): LocalDate = LocalDate.now(zoneId)
}
