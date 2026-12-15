package com.stopokhod.app.feature.settings

import androidx.compose.runtime.Immutable
import com.stopokhod.app.core.model.CleanupResult
import com.stopokhod.app.core.model.DistanceUnit
import com.stopokhod.app.core.model.TrashSpec
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.time.LocalDate

/** One workout waiting in the trash bin. */
@Immutable
data class TrashWorkoutUi(
    val id: Long,
    val startedAtEpochMs: Long,
    val deletedAtEpochMs: Long,
    val distanceMeters: Float,
    val steps: Int,
    val hasRoute: Boolean,
    val remainingDays: Int,
)

/** Which period unit the cleanup card is currently selecting. */
enum class CleanupMode {
    YEAR,
    MONTH,
    OLDER_THAN,
}

/** Counts and size of the persisted history shown at the top of the deletion screen. */
@Immutable
data class StorageUiState(
    val databaseBytes: Long = 0L,
    val workoutCount: Int = 0,
    val stepDayCount: Int = 0,
    val oldestWorkout: LocalDate? = null,
    val oldestStep: LocalDate? = null,
    val shouldSuggestArchive: Boolean = false,
)

/** Preview of a period cleanup; null while the preview request is still running or failed. */
@Immutable
data class CleanupPreviewUiState(
    val workoutCount: Int = 0,
    val stepDayCount: Int = 0,
) {
    val hasData: Boolean get() = workoutCount > 0 || stepDayCount > 0
}

/** Outcome of the last destructive or export action on the deletion screen. */
@Immutable
data class DeletionActionState(
    val movedToTrash: Boolean = false,
    val restored: Boolean = false,
    val trashEmptied: Boolean = false,
    val allDataDeleted: Boolean = false,
    val cleanup: CleanupResult? = null,
    val exportedWorkouts: Int? = null,
    val exportFailed: Boolean = false,
    val failed: Boolean = false,
)

/** Everything the data deletion screen renders. */
@Immutable
data class DataDeletionUiState(
    val activeWorkouts: Int = 0,
    val trash: ImmutableList<TrashWorkoutUi> = persistentListOf(),
    val retentionDays: Int = TrashSpec.DEFAULT_RETENTION_DAYS,
    val action: DeletionActionState = DeletionActionState(),
    val storage: StorageUiState = StorageUiState(),
    val cleanupMode: CleanupMode = CleanupMode.OLDER_THAN,
    val cleanupYear: Int = 2024,
    val cleanupMonth: Int = 1,
    val cleanupOlderThanYears: Int = 3,
    val cleanupPreview: CleanupPreviewUiState? = null,
    val cleanupPreviewFailed: Boolean = false,
    val cleanupCanGoNext: Boolean = true,
    val distanceUnit: DistanceUnit = DistanceUnit.KM,
)
