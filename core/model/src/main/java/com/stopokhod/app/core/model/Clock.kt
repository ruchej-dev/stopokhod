package com.stopokhod.app.core.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Source of the current date and time.
 *
 * Injected everywhere a "day" is derived so that day rollover logic is testable and independent
 * of the system clock (docs/AUDIT.md O4). Implementations must be cheap and thread-safe.
 */
interface Clock {
    /** The user's current local date; the day boundary is defined by the device time zone. */
    fun today(): LocalDate

    /** Wall-clock instant, used for storage timestamps (never for measuring intervals). */
    fun now(): Instant

    /** Time zone used to map stored epoch timestamps back to calendar days. */
    fun zone(): ZoneId = ZoneId.systemDefault()
}

/** Production clock: the device time zone at the moment of the call. */
class SystemClock(
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) : Clock {
    override fun today(): LocalDate = LocalDate.now(zoneId)

    override fun now(): Instant = Instant.now()

    override fun zone(): ZoneId = zoneId
}
