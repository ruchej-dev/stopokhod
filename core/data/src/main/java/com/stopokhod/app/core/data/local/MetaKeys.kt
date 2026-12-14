package com.stopokhod.app.core.data.local

/** Keys of the small `meta` table (one-shot markers and the raw-counter baseline). */
internal object MetaKeys {
    /** Last raw value of the cumulative step counter, so a restart does not lose steps. */
    const val LAST_RAW = "last_raw"

    /** Last day the repository wrote, used to fill days the device was off (B15). */
    const val LAST_DAY = "last_day"

    /** Timestamp of the one-time import from the legacy `SharedPreferences` storage. */
    const val LEGACY_IMPORTED_AT = "legacy_imported_at"
}
