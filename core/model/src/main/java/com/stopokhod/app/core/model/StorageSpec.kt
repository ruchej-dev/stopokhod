package com.stopokhod.app.core.model

import java.time.LocalDate
import java.time.YearMonth

/** Inclusive range of calendar days used by the history cleanup flow. */
data class DateRange(
    val from: LocalDate,
    val toInclusive: LocalDate,
) {
    init {
        require(!toInclusive.isBefore(from)) { "toInclusive must not be before from" }
    }

    fun contains(date: LocalDate): Boolean = !date.isBefore(from) && !date.isAfter(toInclusive)
}

/** Preview of how many rows a cleanup of a [DateRange] would delete. */
data class CleanupPreview(
    val workoutCount: Int = 0,
    val stepDayCount: Int = 0,
) {
    val hasData: Boolean get() = workoutCount > 0 || stepDayCount > 0
}

/** Result of a completed cleanup. */
data class CleanupResult(
    val deletedWorkouts: Int = 0,
    val deletedStepDays: Int = 0,
)

/**
 * Size of the persisted history, used to suggest archiving before the database grows unbounded.
 *
 * [oldestWorkout] and [oldestStep] are null when the corresponding history is empty.
 */
data class StorageSummary(
    val databaseBytes: Long = 0L,
    val workoutCount: Int = 0,
    val stepDayCount: Int = 0,
    val oldestWorkout: LocalDate? = null,
    val oldestStep: LocalDate? = null,
    val shouldSuggestArchive: Boolean = false,
)

/**
 * Multi-year retention policy for workout history.
 *
 * Steps history is tiny and kept indefinitely. Detailed workouts (GPS route, 5-second samples,
 * laps) are the heavy part: keeping about three years is recommended, after which the user is
 * offered an archive export and an explicit period cleanup. There is no silent auto-deletion of
 * health/activity history; only the trash has an automatic retention window ([TrashSpec]).
 */
object StorageSpec {
    /** Recommended window for keeping detailed workout routes and samples. */
    const val RECOMMENDED_DETAILED_WORKOUT_YEARS = 3

    /** Suggested review threshold by session count. */
    const val RECOMMENDED_WORKOUT_COUNT = 500

    /** Suggested review threshold by SQLite database size (100 MB). */
    const val RECOMMENDED_DATABASE_BYTES = 100L * 1024 * 1024

    /** Lowest year selectable in the cleanup UI, avoids nonsensical ranges before the app existed. */
    const val MIN_YEAR = 2000

    /** Options of the "older than N years" cleanup mode. */
    val OlderThanYearsOptions = listOf(1, 2, 3, 5)

    fun yearRange(year: Int): DateRange =
        DateRange(
            from = LocalDate.of(year, 1, 1),
            toInclusive = LocalDate.of(year, 12, 31),
        )

    fun monthRange(yearMonth: YearMonth): DateRange =
        DateRange(
            from = yearMonth.atDay(1),
            toInclusive = yearMonth.atEndOfMonth(),
        )

    /** Dates strictly before [today] minus [years]; null when the range is empty. */
    fun olderThan(
        today: LocalDate,
        years: Int,
    ): DateRange? {
        val lastIncluded = today.minusYears(years.coerceAtLeast(1).toLong()).minusDays(1)
        val first = LocalDate.of(MIN_YEAR, 1, 1)
        return if (lastIncluded.isBefore(first)) null else DateRange(first, lastIncluded)
    }

    /** True when the history crosses a review threshold and archiving/cleanup should be offered. */
    fun suggestsArchive(
        today: LocalDate,
        summary: StorageSummary,
    ): Boolean {
        val cutoff = today.minusYears(RECOMMENDED_DETAILED_WORKOUT_YEARS.toLong())
        val olderThanRecommended = summary.oldestWorkout?.let { it.isBefore(cutoff) } == true
        return olderThanRecommended ||
            summary.workoutCount >= RECOMMENDED_WORKOUT_COUNT ||
            summary.databaseBytes >= RECOMMENDED_DATABASE_BYTES
    }
}
