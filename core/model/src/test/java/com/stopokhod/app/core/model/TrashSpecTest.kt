package com.stopokhod.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

/** Retention bounds and expiry arithmetic of the workout trash bin. */
class TrashSpecTest {
    private val dayMs = 24 * 60 * 60 * 1000L

    @Test
    fun `retention days are clamped to the supported range`() {
        assertEquals(1, TrashSpec.clampRetentionDays(0))
        assertEquals(1, TrashSpec.clampRetentionDays(-5))
        assertEquals(7, TrashSpec.clampRetentionDays(8))
        assertEquals(3, TrashSpec.clampRetentionDays(3))
        assertEquals(1..7, TrashSpec.RetentionDaysRange)
        assertEquals(7, TrashSpec.DEFAULT_RETENTION_DAYS)
    }

    @Test
    fun `expiry and cutoff follow the selected window`() {
        val now = 1_700_000_000_000L
        val deletedAt = now - 2 * dayMs

        assertEquals(now - 3 * dayMs, TrashSpec.cutoffEpochMs(now, 3))
        assertEquals(deletedAt + 3 * dayMs, TrashSpec.expiresAtEpochMs(deletedAt, 3))
        assertEquals(1, TrashSpec.remainingDays(now, deletedAt, 3))
        assertEquals(0, TrashSpec.remainingDays(now, deletedAt, 2))
        assertEquals(3, TrashSpec.remainingDays(now, now, 3))
    }
}
