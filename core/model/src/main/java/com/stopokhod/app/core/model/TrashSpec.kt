package com.stopokhod.app.core.model

/**
 * Retention policy of the trash bin for deleted workouts and routes.
 *
 * Deleted sessions are soft-deleted in storage and stay restorable until the retention window
 * ends; expired entries are purged when the app starts or the trash is opened. The product
 * deliberately caps the window at seven days so forgotten routes do not occupy storage forever.
 */
object TrashSpec {
    const val DEFAULT_RETENTION_DAYS = 7
    const val MIN_RETENTION_DAYS = 1
    const val MAX_RETENTION_DAYS = 7

    val RetentionDaysRange = MIN_RETENTION_DAYS..MAX_RETENTION_DAYS

    private const val DAY_MS = 24 * 60 * 60 * 1000L

    /** Clamps any persisted or UI value into the supported day range. */
    fun clampRetentionDays(days: Int): Int = days.coerceIn(MIN_RETENTION_DAYS, MAX_RETENTION_DAYS)

    /** Timestamp before which deleted entries are expired for the given retention window. */
    fun cutoffEpochMs(
        nowEpochMs: Long,
        retentionDays: Int,
    ): Long = nowEpochMs - clampRetentionDays(retentionDays) * DAY_MS

    /** Moment when an entry deleted at [deletedAtEpochMs] becomes eligible for purging. */
    fun expiresAtEpochMs(
        deletedAtEpochMs: Long,
        retentionDays: Int,
    ): Long = deletedAtEpochMs + clampRetentionDays(retentionDays) * DAY_MS

    /** Whole or partial days left before purging; 0 when the retention window already ended. */
    fun remainingDays(
        nowEpochMs: Long,
        deletedAtEpochMs: Long,
        retentionDays: Int,
    ): Int {
        val remainingMs = expiresAtEpochMs(deletedAtEpochMs, retentionDays) - nowEpochMs
        if (remainingMs <= 0L) return 0
        return ((remainingMs + DAY_MS - 1) / DAY_MS).toInt()
    }
}
