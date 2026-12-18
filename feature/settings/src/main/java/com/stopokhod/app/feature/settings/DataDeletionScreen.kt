package com.stopokhod.app.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.core.designsystem.components.ActionRow
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.components.SectionDescription
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatDecimal
import com.stopokhod.app.core.designsystem.formatDistance
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.designsystem.formatLongDate
import com.stopokhod.app.core.designsystem.formatMonthYear
import com.stopokhod.app.core.designsystem.formatShortDateTime
import com.stopokhod.app.core.designsystem.theme.Dimensions
import com.stopokhod.app.core.designsystem.theme.Spacing
import com.stopokhod.app.core.model.StorageSpec
import com.stopokhod.app.core.model.TrashSpec
import java.time.YearMonth
import java.util.Locale
import com.stopokhod.app.core.designsystem.R as DesignR

@Composable
fun DataDeletionRoute(
    onBack: () -> Unit,
    viewModel: DataDeletionViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val exportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) viewModel.exportDataJson(uri.toString())
        }
    DataDeletionScreen(
        state = state,
        onBack = onBack,
        onRetentionDaysChange = viewModel::setRetentionDays,
        onMoveAllToTrash = viewModel::moveAllToTrash,
        onRestore = viewModel::restore,
        onEmptyTrash = viewModel::emptyTrash,
        onDeleteAllData = viewModel::deleteAllData,
        onCleanupModeChange = viewModel::setCleanupMode,
        onCleanupShift = viewModel::shiftCleanupPeriod,
        onCleanupOlderYearsChange = viewModel::setCleanupOlderThanYears,
        onDeleteCleanupPeriod = viewModel::deleteCleanupPeriod,
        onExportData = { exportLauncher.launch("stopokhod-export.json") },
    )
}

@Suppress("LongMethod", "LongParameterList")
@Composable
fun DataDeletionScreen(
    state: DataDeletionUiState,
    onBack: () -> Unit,
    onRetentionDaysChange: (Int) -> Unit = {},
    onMoveAllToTrash: () -> Unit = {},
    onRestore: (Long) -> Unit = {},
    onEmptyTrash: () -> Unit = {},
    onDeleteAllData: () -> Unit = {},
    onCleanupModeChange: (CleanupMode) -> Unit = {},
    onCleanupShift: (Long) -> Unit = {},
    onCleanupOlderYearsChange: (Int) -> Unit = {},
    onDeleteCleanupPeriod: () -> Unit = {},
    onExportData: () -> Unit = {},
) {
    val locale = currentLocale()
    var confirmMoveAll by rememberSaveable { mutableStateOf(false) }
    var confirmEmptyTrash by rememberSaveable { mutableStateOf(false) }
    var confirmDeleteAll by rememberSaveable { mutableStateOf(false) }
    var confirmCleanup by rememberSaveable { mutableStateOf(false) }
    val message = deletionMessage(state.action)
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("data_deletion_screen"),
        contentPadding =
            PaddingValues(
                start = Dimensions.screenHorizontal,
                end = Dimensions.screenHorizontal,
                bottom = Spacing.xxl,
            ),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        deletionHeaderItems(onBack = onBack)
        item(key = "storage") {
            StorageCard(
                state = state,
                locale = locale,
                onExportData = onExportData,
            )
        }
        item(key = "cleanup") {
            CleanupCard(
                state = state,
                locale = locale,
                onModeChange = onCleanupModeChange,
                onShift = onCleanupShift,
                onOlderYearsChange = onCleanupOlderYearsChange,
                onDeleteClick = { confirmCleanup = true },
            )
        }
        trashItems(
            state = state,
            locale = locale,
            onRetentionDaysChange = onRetentionDaysChange,
            onRestore = onRestore,
            onEmptyTrashClick = { confirmEmptyTrash = true },
        )
        deletionActionItems(
            state = state,
            message = message,
            onMoveAllClick = { confirmMoveAll = true },
            onDeleteAllClick = { confirmDeleteAll = true },
        )
    }
    DeletionDialogs(
        state = state,
        confirmMoveAll = confirmMoveAll,
        confirmEmptyTrash = confirmEmptyTrash,
        confirmDeleteAll = confirmDeleteAll,
        confirmCleanup = confirmCleanup,
        onDismissMoveAll = { confirmMoveAll = false },
        onDismissEmptyTrash = { confirmEmptyTrash = false },
        onDismissDeleteAll = { confirmDeleteAll = false },
        onDismissCleanup = { confirmCleanup = false },
        onConfirmMoveAll = {
            confirmMoveAll = false
            onMoveAllToTrash()
        },
        onConfirmEmptyTrash = {
            confirmEmptyTrash = false
            onEmptyTrash()
        },
        onConfirmDeleteAll = {
            confirmDeleteAll = false
            onDeleteAllData()
        },
        onConfirmCleanup = {
            confirmCleanup = false
            onDeleteCleanupPeriod()
        },
    )
}

private fun LazyListScope.deletionHeaderItems(onBack: () -> Unit) {
    item(key = "header") {
        ScreenHeader(
            title = stringResource(R.string.data_deletion_title),
            onBack = onBack,
        )
    }
    item(key = "intro") {
        Text(
            text = stringResource(R.string.data_deletion_intro),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Suppress("LongMethod")
@Composable
private fun StorageCard(
    state: DataDeletionUiState,
    locale: Locale,
    onExportData: () -> Unit,
) {
    val storage = state.storage
    val megabytes = formatDecimal(storage.databaseBytes / BYTES_PER_MEGABYTE, locale, decimals = 1)
    SectionCard(
        title = stringResource(R.string.data_cleanup_storage_title),
        modifier = Modifier.testTag("data_cleanup_storage_card"),
    ) {
        SectionDescription(
            text =
                stringResource(
                    R.string.data_cleanup_storage_desc,
                    formatInt(StorageSpec.RECOMMENDED_DETAILED_WORKOUT_YEARS, locale),
                ),
        )
        Spacer(Modifier.height(Spacing.md))
        Text(
            text =
                stringResource(
                    R.string.data_cleanup_size,
                    stringResource(R.string.data_cleanup_megabytes, megabytes),
                ),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag("data_cleanup_size"),
        )
        Text(
            text =
                stringResource(
                    R.string.data_cleanup_workouts_steps,
                    stringResource(R.string.data_cleanup_workouts, formatInt(storage.workoutCount, locale)),
                    stringResource(R.string.data_cleanup_steps, formatInt(storage.stepDayCount, locale)),
                ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text =
                storage.oldestWorkout?.let {
                    stringResource(R.string.data_cleanup_oldest, formatLongDate(it, locale))
                } ?: stringResource(R.string.data_cleanup_oldest_none),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (storage.shouldSuggestArchive) {
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text = stringResource(R.string.data_cleanup_archive_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.testTag("data_cleanup_archive_hint"),
            )
        }
        Spacer(Modifier.height(Spacing.md))
        OutlinedButton(
            onClick = onExportData,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimensions.touchTarget)
                    .testTag("data_cleanup_export_json"),
        ) {
            Text(stringResource(R.string.data_cleanup_export_json))
        }
        state.action.exportedWorkouts?.let { workouts ->
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = stringResource(R.string.settings_export_json_success, workouts),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.testTag("data_cleanup_export_success"),
            )
        }
        if (state.action.exportFailed) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = stringResource(R.string.settings_export_json_error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("data_cleanup_export_error"),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Suppress("LongMethod")
@Composable
private fun CleanupCard(
    state: DataDeletionUiState,
    locale: Locale,
    onModeChange: (CleanupMode) -> Unit,
    onShift: (Long) -> Unit,
    onOlderYearsChange: (Int) -> Unit,
    onDeleteClick: () -> Unit,
) {
    SectionCard(
        title = stringResource(R.string.data_cleanup_period_title),
        modifier = Modifier.testTag("data_cleanup_card"),
    ) {
        SectionDescription(text = stringResource(R.string.data_cleanup_period_desc))
        Spacer(Modifier.height(Spacing.md))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = state.cleanupMode == CleanupMode.OLDER_THAN,
                onClick = { onModeChange(CleanupMode.OLDER_THAN) },
                label = { Text(stringResource(R.string.data_cleanup_mode_older)) },
                modifier = Modifier.testTag("data_cleanup_mode_older"),
            )
            FilterChip(
                selected = state.cleanupMode == CleanupMode.YEAR,
                onClick = { onModeChange(CleanupMode.YEAR) },
                label = { Text(stringResource(R.string.data_cleanup_mode_year)) },
                modifier = Modifier.testTag("data_cleanup_mode_year"),
            )
            FilterChip(
                selected = state.cleanupMode == CleanupMode.MONTH,
                onClick = { onModeChange(CleanupMode.MONTH) },
                label = { Text(stringResource(R.string.data_cleanup_mode_month)) },
                modifier = Modifier.testTag("data_cleanup_mode_month"),
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        if (state.cleanupMode == CleanupMode.OLDER_THAN) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StorageSpec.OlderThanYearsOptions.forEach { years ->
                    FilterChip(
                        selected = state.cleanupOlderThanYears == years,
                        onClick = { onOlderYearsChange(years) },
                        label = {
                            Text(
                                pluralStringResource(
                                    R.plurals.data_cleanup_older_years,
                                    years,
                                    years,
                                ),
                            )
                        },
                        modifier = Modifier.testTag("data_cleanup_older_$years"),
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { onShift(-1) },
                    modifier = Modifier.testTag("data_cleanup_prev"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.data_cleanup_prev),
                    )
                }
                Text(
                    text =
                        if (state.cleanupMode == CleanupMode.YEAR) {
                            formatInt(state.cleanupYear, locale)
                        } else {
                            formatMonthYear(YearMonth.of(state.cleanupYear, state.cleanupMonth), locale)
                        },
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).testTag("data_cleanup_period"),
                )
                IconButton(
                    onClick = { onShift(1) },
                    enabled = state.cleanupCanGoNext,
                    modifier = Modifier.testTag("data_cleanup_next"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = stringResource(R.string.data_cleanup_next),
                    )
                }
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        CleanupPreview(state = state, locale = locale)
        Spacer(Modifier.height(Spacing.sm))
        Button(
            onClick = onDeleteClick,
            enabled = state.cleanupPreview?.hasData == true,
            colors =
                androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                ),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimensions.touchTarget)
                    .testTag("data_cleanup_delete_button"),
        ) {
            Text(stringResource(R.string.data_cleanup_delete_button))
        }
    }
}

@Composable
private fun CleanupPreview(
    state: DataDeletionUiState,
    locale: Locale,
) {
    val preview = state.cleanupPreview
    when {
        state.cleanupPreviewFailed -> {
            Text(
                text = stringResource(R.string.data_cleanup_preview_failed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("data_cleanup_preview_failed"),
            )
        }

        preview == null -> {
            Unit
        }

        !preview.hasData -> {
            Text(
                text = stringResource(R.string.data_cleanup_preview_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("data_cleanup_preview_empty"),
            )
        }

        else -> {
            Text(
                text =
                    stringResource(
                        R.string.data_cleanup_preview,
                        pluralStringResource(
                            R.plurals.data_cleanup_workouts_count,
                            preview.workoutCount,
                            formatInt(preview.workoutCount, locale),
                        ),
                        pluralStringResource(
                            R.plurals.data_cleanup_step_days_count,
                            preview.stepDayCount,
                            formatInt(preview.stepDayCount, locale),
                        ),
                    ),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.testTag("data_cleanup_preview"),
            )
        }
    }
}

private fun LazyListScope.trashItems(
    state: DataDeletionUiState,
    locale: Locale,
    onRetentionDaysChange: (Int) -> Unit,
    onRestore: (Long) -> Unit,
    onEmptyTrashClick: () -> Unit,
) {
    item(key = "trash_config") {
        TrashConfigCard(state = state, onRetentionDaysChange = onRetentionDaysChange)
    }
    items(items = state.trash, key = { "trash_${it.id}" }) { item ->
        TrashWorkoutCard(item = item, locale = locale, state = state, onRestore = { onRestore(item.id) })
    }
    if (state.trash.isNotEmpty()) {
        item(key = "trash_actions") {
            SectionCard(modifier = Modifier.testTag("data_deletion_trash_actions")) {
                ActionRow(
                    title = stringResource(R.string.data_deletion_empty_trash),
                    onClick = onEmptyTrashClick,
                    danger = true,
                    showChevron = false,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                    },
                    modifier = Modifier.testTag("data_deletion_empty_trash"),
                )
            }
        }
    }
}

private fun LazyListScope.deletionActionItems(
    state: DataDeletionUiState,
    message: String?,
    onMoveAllClick: () -> Unit,
    onDeleteAllClick: () -> Unit,
) {
    item(key = "delete_actions") {
        DeleteActionsCard(
            activeWorkouts = state.activeWorkouts,
            onMoveAllClick = onMoveAllClick,
            onDeleteAllClick = onDeleteAllClick,
        )
    }
    if (message != null) {
        item(key = "message") {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color =
                    if (state.action.failed) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.secondary
                    },
                modifier = Modifier.padding(horizontal = 4.dp).testTag("data_deletion_message"),
            )
        }
    }
}

@Composable
private fun deletionMessage(action: DeletionActionState): String? =
    when {
        action.failed && action.cleanup == null && action.exportedWorkouts == null && !action.exportFailed -> {
            stringResource(R.string.settings_delete_error)
        }

        action.exportedWorkouts != null -> {
            null
        }

        action.exportFailed -> {
            null
        }

        action.cleanup != null -> {
            val result = action.cleanup
            stringResource(
                R.string.data_cleanup_done_message,
                pluralStringResource(
                    R.plurals.data_cleanup_workouts_count,
                    result.deletedWorkouts,
                    result.deletedWorkouts,
                ),
                pluralStringResource(
                    R.plurals.data_cleanup_step_days_count,
                    result.deletedStepDays,
                    result.deletedStepDays,
                ),
            )
        }

        action.movedToTrash -> {
            stringResource(R.string.data_deletion_moved_message)
        }

        action.restored -> {
            stringResource(R.string.data_deletion_restored_message)
        }

        action.trashEmptied -> {
            stringResource(R.string.data_deletion_trash_emptied_message)
        }

        action.allDataDeleted -> {
            stringResource(R.string.settings_delete_success)
        }

        action.failed -> {
            stringResource(R.string.settings_delete_error)
        }

        else -> {
            null
        }
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrashConfigCard(
    state: DataDeletionUiState,
    onRetentionDaysChange: (Int) -> Unit,
) {
    SectionCard(
        title = stringResource(R.string.data_deletion_trash_title),
        modifier = Modifier.testTag("data_deletion_trash_card"),
    ) {
        SectionDescription(text = stringResource(R.string.data_deletion_trash_desc))
        Spacer(Modifier.height(Spacing.md))
        Text(
            text = stringResource(R.string.data_deletion_retention_title),
            style = MaterialTheme.typography.labelLarge,
        )
        Spacer(Modifier.height(Spacing.xs))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TrashSpec.RetentionDaysRange.forEach { days ->
                FilterChip(
                    selected = state.retentionDays == days,
                    onClick = { onRetentionDaysChange(days) },
                    label = {
                        Text(pluralStringResource(R.plurals.data_deletion_retention_days, days, days))
                    },
                    modifier = Modifier.testTag("data_deletion_retention_$days"),
                )
            }
        }
        if (state.trash.isEmpty()) {
            Spacer(Modifier.height(Spacing.md))
            Text(
                text = stringResource(R.string.data_deletion_trash_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("data_deletion_trash_empty"),
            )
        }
    }
}

@Composable
private fun TrashWorkoutCard(
    item: TrashWorkoutUi,
    locale: Locale,
    state: DataDeletionUiState,
    onRestore: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().testTag("data_deletion_trash_${item.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(Modifier.padding(Dimensions.cardPadding)) {
            TrashWorkoutDetails(item = item, locale = locale, distanceUnit = state.distanceUnit)
            Spacer(Modifier.height(Spacing.sm))
            OutlinedButton(
                onClick = onRestore,
                modifier =
                    Modifier
                        .heightIn(min = Dimensions.touchTarget)
                        .testTag("data_deletion_restore_${item.id}"),
            ) {
                Text(stringResource(R.string.data_deletion_restore))
            }
        }
    }
}

@Composable
private fun TrashWorkoutDetails(
    item: TrashWorkoutUi,
    locale: Locale,
    distanceUnit: com.stopokhod.app.core.model.DistanceUnit,
) {
    Text(
        text = formatShortDateTime(item.startedAtEpochMs, locale),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
    )
    Spacer(Modifier.height(Spacing.xxs))
    Text(
        text =
            stringResource(
                R.string.data_deletion_trash_summary,
                formatDistance(item.distanceMeters, distanceUnit, locale),
                pluralStringResource(
                    DesignR.plurals.steps_count,
                    item.steps,
                    formatInt(item.steps, locale),
                ),
            ),
        style = MaterialTheme.typography.bodyMedium,
    )
    Spacer(Modifier.height(Spacing.xs))
    Text(
        text =
            stringResource(
                R.string.data_deletion_trash_deleted_at,
                formatShortDateTime(item.deletedAtEpochMs, locale),
            ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
        text =
            if (item.remainingDays <= 0) {
                stringResource(R.string.data_deletion_trash_expiring)
            } else {
                pluralStringResource(
                    R.plurals.data_deletion_trash_days_left,
                    item.remainingDays,
                    item.remainingDays,
                )
            },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun DeleteActionsCard(
    activeWorkouts: Int,
    onMoveAllClick: () -> Unit,
    onDeleteAllClick: () -> Unit,
) {
    SectionCard(
        title = stringResource(R.string.data_deletion_delete_section),
        modifier = Modifier.testTag("data_deletion_actions"),
    ) {
        ActionRow(
            title = stringResource(R.string.action_delete_all_workouts),
            description =
                if (activeWorkouts == 0) {
                    stringResource(R.string.data_deletion_no_active_workouts)
                } else {
                    pluralStringResource(
                        R.plurals.data_deletion_active_workouts,
                        activeWorkouts,
                        activeWorkouts,
                    )
                },
            onClick = onMoveAllClick,
            enabled = activeWorkouts > 0,
            showChevron = false,
            modifier = Modifier.testTag("data_deletion_move_all"),
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ActionRow(
            title = stringResource(R.string.action_delete_all_data),
            description = stringResource(R.string.settings_delete_confirm_body),
            onClick = onDeleteAllClick,
            danger = true,
            showChevron = false,
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            modifier = Modifier.testTag("data_deletion_delete_all"),
        )
    }
}

@Suppress("LongParameterList")
@Composable
private fun DeletionDialogs(
    state: DataDeletionUiState,
    confirmMoveAll: Boolean,
    confirmEmptyTrash: Boolean,
    confirmDeleteAll: Boolean,
    confirmCleanup: Boolean,
    onDismissMoveAll: () -> Unit,
    onDismissEmptyTrash: () -> Unit,
    onDismissDeleteAll: () -> Unit,
    onDismissCleanup: () -> Unit,
    onConfirmMoveAll: () -> Unit,
    onConfirmEmptyTrash: () -> Unit,
    onConfirmDeleteAll: () -> Unit,
    onConfirmCleanup: () -> Unit,
) {
    if (confirmMoveAll) {
        ConfirmDialog(
            title = stringResource(R.string.data_deletion_move_all_confirm_title),
            body =
                pluralStringResource(
                    R.plurals.data_deletion_move_all_confirm_body,
                    state.activeWorkouts,
                    state.activeWorkouts,
                    state.retentionDays,
                ),
            confirmLabel = stringResource(R.string.data_deletion_move_all_confirm_action),
            confirmTag = "data_deletion_move_all_confirm",
            cancelTag = "data_deletion_move_all_cancel",
            onConfirm = onConfirmMoveAll,
            onDismiss = onDismissMoveAll,
        )
    }
    if (confirmEmptyTrash) {
        ConfirmDialog(
            title = stringResource(R.string.data_deletion_empty_trash_title),
            body = stringResource(R.string.data_deletion_empty_trash_body),
            confirmLabel = stringResource(R.string.data_deletion_empty_trash_confirm),
            confirmTag = "data_deletion_empty_trash_confirm",
            cancelTag = "data_deletion_empty_trash_cancel",
            onConfirm = onConfirmEmptyTrash,
            onDismiss = onDismissEmptyTrash,
        )
    }
    if (confirmDeleteAll) {
        ConfirmDialog(
            title = stringResource(R.string.settings_delete_confirm_title),
            body = stringResource(R.string.settings_delete_confirm_body),
            confirmLabel = stringResource(R.string.action_delete),
            confirmTag = "data_deletion_delete_all_confirm",
            cancelTag = "data_deletion_delete_all_cancel",
            onConfirm = onConfirmDeleteAll,
            onDismiss = onDismissDeleteAll,
        )
    }
    if (confirmCleanup) {
        val preview = state.cleanupPreview
        val workouts = preview?.workoutCount ?: 0
        val stepDays = preview?.stepDayCount ?: 0
        ConfirmDialog(
            title = stringResource(R.string.data_cleanup_confirm_title),
            body =
                stringResource(
                    R.string.data_cleanup_confirm_body,
                    pluralStringResource(R.plurals.data_cleanup_workouts_count, workouts, workouts),
                    pluralStringResource(R.plurals.data_cleanup_step_days_count, stepDays, stepDays),
                ),
            confirmLabel = stringResource(R.string.data_cleanup_delete_button),
            confirmTag = "data_cleanup_confirm",
            cancelTag = "data_cleanup_cancel",
            onConfirm = onConfirmCleanup,
            onDismiss = onDismissCleanup,
        )
    }
}

@Composable
private fun ConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    confirmTag: String,
    cancelTag: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag(confirmTag)) {
                Text(confirmLabel, color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag(cancelTag)) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

private const val BYTES_PER_MEGABYTE = 1024f * 1024f
