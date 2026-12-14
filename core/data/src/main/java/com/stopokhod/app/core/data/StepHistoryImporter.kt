package com.stopokhod.app.core.data

import com.stopokhod.app.core.data.local.MetaDao
import com.stopokhod.app.core.data.local.MetaEntity
import com.stopokhod.app.core.data.local.MetaKeys
import com.stopokhod.app.core.data.local.StepDayDao
import com.stopokhod.app.core.data.local.toEntity
import com.stopokhod.app.core.data.local.toStorageKey
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.StepDay

/**
 * One-time import of the legacy `SharedPreferences` step storage into Room.
 *
 * Guarantees (docs/AUDIT.md B14, docs/REFACTOR_PLAN.md R2.1):
 *  - runs at most once, guarded by a marker in the same database (`meta` table);
 *  - idempotent by construction: rows are inserted with `OR IGNORE`, so a row that already exists
 *    (for example today's, written by the running app) always wins;
 *  - the legacy files are left untouched as a fallback for one release.
 */
internal class StepHistoryImporter(
    private val dao: StepDayDao,
    private val metaDao: MetaDao,
    private val legacy: LegacySteps,
    private val clock: Clock,
) {
    /** Returns true when the import ran during this call. */
    suspend fun importIfNeeded(): Boolean {
        if (metaDao.get(MetaKeys.LEGACY_IMPORTED_AT) != null) return false

        val now = clock.now()
        val snapshot = legacy.snapshot()
        if (snapshot != null) {
            val days = snapshot.history.toMutableMap()
            // A legacy "today" is only imported when it is still today: yesterday's value is
            // already part of the packed history.
            if (snapshot.today != null && snapshot.today == clock.today()) {
                days[snapshot.today] = snapshot.todaySteps
            }
            if (days.isNotEmpty()) {
                dao.insertIfAbsent(days.map { StepDay(it.key, it.value).toEntity(now) })
            }
            snapshot.today?.let { putIfAbsent(MetaKeys.LAST_DAY, it.toStorageKey()) }
            snapshot.lastRaw?.let { putIfAbsent(MetaKeys.LAST_RAW, it.toString()) }
        }

        metaDao.put(MetaEntity(MetaKeys.LEGACY_IMPORTED_AT, now.toString()))
        return true
    }

    private suspend fun putIfAbsent(
        key: String,
        value: String,
    ) {
        if (metaDao.get(key) == null) metaDao.put(MetaEntity(key, value))
    }
}
