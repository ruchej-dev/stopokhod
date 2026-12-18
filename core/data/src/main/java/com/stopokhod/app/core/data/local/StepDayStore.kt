package com.stopokhod.app.core.data.local

import android.util.Log
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.StepDay
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * Room-backed storage for the per-day step history.
 *
 * Owns the storage format: ISO date keys, one row per day, explicit zero rows for days without
 * data (docs/AUDIT.md B15). The repository above it owns the in-memory counter and decides *what*
 * to write; this class only decides *how* and reports failures instead of throwing them at the
 * sensor path.
 *
 * @param retentionDays how many days of history are kept
 */
internal class StepDayStore(
    private val dao: StepDayDao,
    private val metaDao: MetaDao,
    private val clock: Clock,
    private val retentionDays: Long,
) {
    /** State restored after process death. */
    data class Restored(
        val steps: Int,
        /** Raw counter baseline, but only when it belongs to today. */
        val lastRaw: Float?,
        /** Monotonic time of the raw baseline, or null when unknown/not today. */
        val lastRawAtMs: Long?,
    )

    suspend fun restoreToday(): Restored {
        val today = clock.today()
        val steps = dao.get(today.toStorageKey())?.toStepDay()?.steps ?: 0
        val storedRaw = metaDao.get(MetaKeys.LAST_RAW)?.toFloatOrNull()
        val storedRawAt = metaDao.get(MetaKeys.LAST_RAW_ELAPSED)?.toLongOrNull()
        val storedDay = metaDao.get(MetaKeys.LAST_DAY)?.let(::parseDayOrNull)
        val belongsToToday = storedDay == today
        return Restored(
            steps = steps,
            lastRaw = storedRaw.takeIf { belongsToToday },
            lastRawAtMs = storedRawAt?.takeIf { belongsToToday },
        )
    }

    /** Writes the closed days (and gap days) and today's row. Returns false when nothing was saved. */
    suspend fun persist(
        closed: List<StepDay>,
        today: StepDay,
        lastRaw: Float,
        lastRawAtMs: Long,
    ): Boolean =
        safely("persist steps for ${today.date}") {
            val now = clock.now()
            if (closed.isNotEmpty()) {
                dao.upsertAll(closed.map { it.toEntity(now) })
            }
            dao.upsert(today.toEntity(now))
            metaDao.put(MetaEntity(MetaKeys.LAST_DAY, today.date.toStorageKey()))
            if (lastRaw >= 0f) {
                metaDao.put(MetaEntity(MetaKeys.LAST_RAW, lastRaw.toString()))
            }
            if (lastRaw >= 0f && lastRawAtMs >= 0L) {
                metaDao.put(MetaEntity(MetaKeys.LAST_RAW_ELAPSED, lastRawAtMs.toString()))
            }
        }

    /**
     * Writes arbitrary days (manual correction, CSV import). Existing rows are overwritten.
     * When today is among them the "last day" marker advances, so gap filling keeps working.
     */
    suspend fun writeDays(days: List<StepDay>): Boolean {
        if (days.isEmpty()) return true
        return safely("write ${days.size} days") {
            val now = clock.now()
            dao.upsertAll(days.map { it.toEntity(now) })
            val today = clock.today()
            if (days.any { it.date == today }) {
                metaDao.put(MetaEntity(MetaKeys.LAST_DAY, today.toStorageKey()))
            }
        }
    }

    /** Days the device was off are written as explicit zeros so charts stay stable (B15). */
    suspend fun fillGapDays() {
        val today = clock.today()
        val lastDay = metaDao.get(MetaKeys.LAST_DAY)?.let(::parseDayOrNull) ?: return
        if (!lastDay.isBefore(today)) return

        val gapDays = mutableListOf<StepDay>()
        var date = lastDay.plusDays(1)
        while (date.isBefore(today) && gapDays.size < retentionDays.toInt()) {
            gapDays.add(StepDay(date, 0))
            date = date.plusDays(1)
        }
        if (gapDays.size == retentionDays.toInt()) {
            Log.w(TAG, "Gap since $lastDay truncated to $retentionDays days")
        }
        if (gapDays.isEmpty()) return

        safely("fill the days between $lastDay and $today") {
            dao.insertIfAbsent(gapDays.map { it.toEntity(clock.now()) })
        }
    }

    /** Deletes every stored day and meta marker. Returns false when the wipe failed. */
    suspend fun clearAll(): Boolean =
        safely("delete the step storage") {
            dao.deleteAll()
            metaDao.deleteAll()
        }

    /** Drops rows older than the retention window. */
    suspend fun trimOldDays() {
        val threshold = clock.today().minusDays(retentionDays).toStorageKey()
        val removed =
            safely("trim the step history") {
                val count = dao.trim(threshold)
                if (count > 0) Log.i(TAG, "Trimmed $count history rows older than $threshold")
            }
        if (!removed) Log.w(TAG, "The step history was not trimmed")
    }

    /**
     * Runs [block] and turns storage failures into a log entry.
     *
     * Room surfaces framework exceptions (`SQLiteException`, `IllegalStateException` when the file
     * cannot be opened); the caller retries or reports them. Cancellation is always rethrown so a
     * cancelled scope is not silently ignored.
     */
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private suspend fun safely(
        context: String,
        block: suspend () -> Unit,
    ): Boolean =
        try {
            block()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cannot $context", e)
            false
        }

    private fun parseDayOrNull(raw: String): LocalDate? =
        try {
            LocalDate.parse(raw)
        } catch (e: DateTimeParseException) {
            Log.w(TAG, "Ignoring invalid stored day: $raw", e)
            null
        }

    private companion object {
        const val TAG = "StepDayStore"
    }
}
