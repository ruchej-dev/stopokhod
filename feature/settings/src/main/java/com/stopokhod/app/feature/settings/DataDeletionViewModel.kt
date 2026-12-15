package com.stopokhod.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.core.data.DataManagement
import com.stopokhod.app.core.data.WorkoutRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.CleanupPreview
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.DateRange
import com.stopokhod.app.core.model.StorageSpec
import com.stopokhod.app.core.model.StorageSummary
import com.stopokhod.app.core.model.TrashSpec
import com.stopokhod.app.core.model.WorkoutSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.YearMonth
import javax.inject.Inject

/**
 * State and destructive actions of the dedicated data deletion screen: storage summary, period
 * cleanup, trash retention, restoring/emptying the trash and the full app-data reset.
 */
@Suppress("TooManyFunctions")
@HiltViewModel
class DataDeletionViewModel
    @Inject
    constructor(
        private val workouts: WorkoutRepository,
        private val settings: SettingsRepository,
        private val dataManagement: DataManagement,
        private val clock: Clock,
    ) : ViewModel() {
        private val local =
            MutableStateFlow(
                LocalState(
                    cleanupYear = clock.today().year,
                    cleanupMonth = clock.today().monthValue,
                    cleanupOlderThanYears = DEFAULT_OLDER_THAN_YEARS,
                    cleanupPreviewKey =
                        previewKey(
                            CleanupMode.OLDER_THAN,
                            clock.today().year,
                            clock.today().monthValue,
                            DEFAULT_OLDER_THAN_YEARS,
                        ),
                ),
            )

        val uiState: StateFlow<DataDeletionUiState> =
            combine(
                workouts.activeCount,
                workouts.trash,
                settings.settings,
                local,
            ) { activeCount, trash, userSettings, localState ->
                val retentionDays = TrashSpec.clampRetentionDays(userSettings.trashRetentionDays)
                val now = clock.now().toEpochMilli()
                DataDeletionUiState(
                    activeWorkouts = activeCount,
                    trash =
                        trash
                            .map { it.toTrashUi(now, retentionDays) }
                            .toImmutableList(),
                    retentionDays = retentionDays,
                    action = localState.action,
                    storage = localState.storage.toUi(),
                    cleanupMode = localState.cleanupMode,
                    cleanupYear = localState.cleanupYear,
                    cleanupMonth = localState.cleanupMonth,
                    cleanupOlderThanYears = localState.cleanupOlderThanYears,
                    cleanupPreview = localState.cleanupPreview?.toUi(),
                    cleanupPreviewFailed = localState.cleanupPreviewFailed,
                    cleanupCanGoNext =
                        localState.cleanupMode != CleanupMode.OLDER_THAN &&
                            selectedYearMonth(localState).isBefore(YearMonth.from(clock.today())),
                    distanceUnit = userSettings.distanceUnit,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), snapshot())

        init {
            // Purge entries that expired while the screen was not open (startup also runs this).
            viewModelScope.launch {
                workouts.purgeExpired(settings.current().trashRetentionDays)
                refreshStorage()
                refreshCleanupPreview()
            }
        }

        /** Persists the trash window and immediately removes entries outside the shorter window. */
        fun setRetentionDays(days: Int) {
            viewModelScope.launch {
                val clamped = TrashSpec.clampRetentionDays(days)
                val saved = settings.setTrashRetentionDays(clamped)
                val purged =
                    if (saved.isSuccess) {
                        workouts.purgeExpired(clamped)
                    } else {
                        Result.failure(saved.exceptionOrNull() ?: IllegalStateException("Cannot save retention"))
                    }
                local.update {
                    it.copy(action = DeletionActionState(failed = saved.isFailure || purged.isFailure))
                }
                refreshStorage()
            }
        }

        /** Soft-deletes all active workouts; they can be restored until the retention window ends. */
        fun moveAllToTrash() {
            viewModelScope.launch {
                val result = workouts.moveAllToTrash()
                local.update {
                    it.copy(action = DeletionActionState(movedToTrash = result.isSuccess, failed = result.isFailure))
                }
            }
        }

        /** Restores one workout from the trash back to history. */
        fun restore(id: Long) {
            viewModelScope.launch {
                val result = workouts.restore(id)
                local.update {
                    it.copy(action = DeletionActionState(restored = result.isSuccess, failed = result.isFailure))
                }
            }
        }

        /** Permanently deletes everything in the trash. */
        fun emptyTrash() {
            viewModelScope.launch {
                val result = workouts.emptyTrash()
                local.update {
                    it.copy(action = DeletionActionState(trashEmptied = result.isSuccess, failed = result.isFailure))
                }
                refreshStorage()
            }
        }

        fun setCleanupMode(mode: CleanupMode) {
            local.update { state ->
                val next = state.copy(cleanupMode = mode, cleanupPreview = null, cleanupPreviewFailed = false)
                next.copy(cleanupPreviewKey = next.key())
            }
            refreshCleanupPreview()
        }

        /** Moves the selected year/month cursor; future periods are not selectable. */
        fun shiftCleanupPeriod(delta: Long) {
            local.update { state ->
                val next =
                    when (state.cleanupMode) {
                        CleanupMode.YEAR -> {
                            val target =
                                (state.cleanupYear + delta.toInt())
                                    .coerceIn(StorageSpec.MIN_YEAR, clock.today().year)
                            state.copy(cleanupYear = target)
                        }

                        CleanupMode.MONTH -> {
                            val current =
                                YearMonth.of(state.cleanupYear, state.cleanupMonth).plusMonths(delta)
                            val max = YearMonth.from(clock.today())
                            val clamped = if (current.isAfter(max)) max else current
                            val min = YearMonth.of(StorageSpec.MIN_YEAR, 1)
                            val bounded = if (clamped.isBefore(min)) min else clamped
                            state.copy(cleanupYear = bounded.year, cleanupMonth = bounded.monthValue)
                        }

                        CleanupMode.OLDER_THAN -> {
                            state
                        }
                    }
                next.copy(cleanupPreview = null, cleanupPreviewFailed = false, cleanupPreviewKey = next.key())
            }
            refreshCleanupPreview()
        }

        fun setCleanupOlderThanYears(years: Int) {
            val clamped = years.coerceAtLeast(1)
            local.update { state ->
                val next =
                    state.copy(
                        cleanupOlderThanYears = clamped,
                        cleanupPreview = null,
                        cleanupPreviewFailed = false,
                    )
                next.copy(cleanupPreviewKey = next.key())
            }
            refreshCleanupPreview()
        }

        /** Permanently deletes step rows and workouts inside the selected period. */
        fun deleteCleanupPeriod() {
            val range = currentRange(local.value) ?: return
            viewModelScope.launch {
                local.update { it.copy(action = DeletionActionState()) }
                val result = dataManagement.deleteRange(range)
                local.update {
                    it.copy(
                        action =
                            DeletionActionState(
                                cleanup = result.getOrNull(),
                                failed = result.isFailure,
                            ),
                    )
                }
                refreshStorage()
                refreshCleanupPreview()
            }
        }

        /** Writes the full JSON archive into the URI the user picked. */
        fun exportDataJson(documentUri: String) {
            viewModelScope.launch {
                val result = dataManagement.exportDataJson(documentUri)
                local.update {
                    it.copy(
                        action =
                            DeletionActionState(
                                exportedWorkouts = result.getOrNull()?.workouts,
                                exportFailed = result.isFailure,
                                failed = result.isFailure,
                            ),
                    )
                }
            }
        }

        /** Deletes steps, workouts (including trash), settings, diagnostics and cached tiles. */
        fun deleteAllData() {
            viewModelScope.launch {
                val result = dataManagement.deleteAllData()
                local.update {
                    it.copy(
                        action = DeletionActionState(allDataDeleted = result.isSuccess, failed = result.isFailure),
                    )
                }
                refreshStorage()
                refreshCleanupPreview()
            }
        }

        private suspend fun refreshStorage() {
            dataManagement.storageSummary().onSuccess { summary ->
                local.update { it.copy(storage = summary) }
            }
        }

        private fun refreshCleanupPreview() {
            val state = local.value
            val range = currentRange(state) ?: return
            val key = state.key()
            viewModelScope.launch {
                val result = dataManagement.cleanupPreview(range)
                result.fold(
                    onSuccess = { preview ->
                        local.update { current ->
                            if (current.cleanupPreviewKey == key) {
                                current.copy(cleanupPreview = preview, cleanupPreviewFailed = false)
                            } else {
                                current
                            }
                        }
                    },
                    onFailure = {
                        local.update { current ->
                            if (current.cleanupPreviewKey == key) {
                                current.copy(cleanupPreview = null, cleanupPreviewFailed = true)
                            } else {
                                current
                            }
                        }
                    },
                )
            }
        }

        private fun currentRange(state: LocalState): DateRange? =
            when (state.cleanupMode) {
                CleanupMode.YEAR -> StorageSpec.yearRange(state.cleanupYear)
                CleanupMode.MONTH -> StorageSpec.monthRange(YearMonth.of(state.cleanupYear, state.cleanupMonth))
                CleanupMode.OLDER_THAN -> StorageSpec.olderThan(clock.today(), state.cleanupOlderThanYears)
            }

        private fun selectedYearMonth(state: LocalState): YearMonth =
            when (state.cleanupMode) {
                CleanupMode.YEAR -> YearMonth.of(state.cleanupYear, 12)
                CleanupMode.MONTH -> YearMonth.of(state.cleanupYear, state.cleanupMonth)
                CleanupMode.OLDER_THAN -> YearMonth.from(clock.today())
            }

        private fun WorkoutSession.toTrashUi(
            nowEpochMs: Long,
            retentionDays: Int,
        ): TrashWorkoutUi {
            val deletedAt = deletedAtEpochMs ?: nowEpochMs
            return TrashWorkoutUi(
                id = id,
                startedAtEpochMs = startedAtEpochMs,
                deletedAtEpochMs = deletedAt,
                distanceMeters = distanceMeters,
                steps = steps,
                hasRoute = route.size > 1,
                remainingDays = TrashSpec.remainingDays(nowEpochMs, deletedAt, retentionDays),
            )
        }

        private fun StorageSummary.toUi(): StorageUiState =
            StorageUiState(
                databaseBytes = databaseBytes,
                workoutCount = workoutCount,
                stepDayCount = stepDayCount,
                oldestWorkout = oldestWorkout,
                oldestStep = oldestStep,
                shouldSuggestArchive = shouldSuggestArchive,
            )

        private fun CleanupPreview.toUi(): CleanupPreviewUiState =
            CleanupPreviewUiState(workoutCount = workoutCount, stepDayCount = stepDayCount)

        private fun snapshot(): DataDeletionUiState {
            val retentionDays = TrashSpec.clampRetentionDays(settings.settings.value.trashRetentionDays)
            val now = clock.now().toEpochMilli()
            val state = local.value
            return DataDeletionUiState(
                activeWorkouts = workouts.activeCount.value,
                trash =
                    workouts.trash.value
                        .map { it.toTrashUi(now, retentionDays) }
                        .toImmutableList(),
                retentionDays = retentionDays,
                action = state.action,
                storage = state.storage.toUi(),
                cleanupMode = state.cleanupMode,
                cleanupYear = state.cleanupYear,
                cleanupMonth = state.cleanupMonth,
                cleanupOlderThanYears = state.cleanupOlderThanYears,
                cleanupPreview = state.cleanupPreview?.toUi(),
                cleanupPreviewFailed = state.cleanupPreviewFailed,
                cleanupCanGoNext =
                    state.cleanupMode != CleanupMode.OLDER_THAN &&
                        selectedYearMonth(state).isBefore(YearMonth.from(clock.today())),
                distanceUnit = settings.settings.value.distanceUnit,
            )
        }

        private data class LocalState(
            val action: DeletionActionState = DeletionActionState(),
            val storage: StorageSummary = StorageSummary(),
            val cleanupMode: CleanupMode = CleanupMode.OLDER_THAN,
            val cleanupYear: Int = 2024,
            val cleanupMonth: Int = 1,
            val cleanupOlderThanYears: Int = 3,
            val cleanupPreview: CleanupPreview? = null,
            val cleanupPreviewFailed: Boolean = false,
            val cleanupPreviewKey: String = "",
        ) {
            fun key(): String = previewKey(cleanupMode, cleanupYear, cleanupMonth, cleanupOlderThanYears)
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
            const val DEFAULT_OLDER_THAN_YEARS = 3

            fun previewKey(
                mode: CleanupMode,
                year: Int,
                month: Int,
                olderYears: Int,
            ): String =
                when (mode) {
                    CleanupMode.YEAR -> "Y:$year"
                    CleanupMode.MONTH -> "M:$year-$month"
                    CleanupMode.OLDER_THAN -> "O:$olderYears"
                }
        }
    }
