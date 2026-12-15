package com.stopokhod.app.feature.workout

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.core.designsystem.components.InfoRow
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.components.StatTile
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatDecimal
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.designsystem.formatShortDateTime
import com.stopokhod.app.core.designsystem.titleRes
import com.stopokhod.app.core.model.TrackingFailure
import com.stopokhod.app.core.model.WorkoutKind
import java.util.Locale
import com.stopokhod.app.core.designsystem.R as DesignR

/** User events of the Workout tab, grouped to keep the screen signature small. */
data class WorkoutActions(
    val onStart: () -> Unit = {},
    val onPause: () -> Unit = {},
    val onResume: () -> Unit = {},
    val onLap: () -> Unit = {},
    val onFinish: () -> Unit = {},
    val onOpenSession: (Long) -> Unit = {},
)

/** User edits of the workout plan on the start card. */
data class WorkoutPlanActions(
    val onKindSelect: (WorkoutKind) -> Unit = {},
    val onLapLengthChange: (String) -> Unit = {},
    val onAutoLapChange: (Boolean) -> Unit = {},
    val onGoalLapsChange: (String) -> Unit = {},
    val onRecordRouteChange: (Boolean) -> Unit = {},
    val onUseGpsDistanceChange: (Boolean) -> Unit = {},
)

@Composable
fun WorkoutRoute(
    onOpenInfo: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCalibration: () -> Unit,
    onOpenDebug: () -> Unit = {},
    locationGranted: Boolean = true,
    onRequestLocation: () -> Unit = {},
    onOpenLocationSettings: () -> Unit = {},
    onOpenRoute: (Long) -> Unit = {},
    viewModel: WorkoutViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val detail = state.detail
    if (detail != null) {
        WorkoutDetailScreen(
            detail = detail,
            onBack = viewModel::closeSession,
            onOpenRoute = onOpenRoute,
        )
        return
    }
    val actions =
        remember(viewModel) {
            WorkoutActions(
                onStart = viewModel::startWorkout,
                onPause = viewModel::pause,
                onResume = viewModel::resume,
                onLap = viewModel::lap,
                onFinish = viewModel::finishWorkout,
                onOpenSession = viewModel::openSession,
            )
        }
    val planActions =
        remember(viewModel) {
            WorkoutPlanActions(
                onKindSelect = viewModel::selectKind,
                onLapLengthChange = viewModel::onLapLengthChange,
                onAutoLapChange = viewModel::onAutoLapChange,
                onGoalLapsChange = viewModel::onGoalLapsChange,
                onRecordRouteChange = viewModel::onRecordRouteChange,
                onUseGpsDistanceChange = viewModel::onUseGpsDistanceChange,
            )
        }
    WorkoutScreen(
        state = state,
        actions = actions,
        planActions = planActions,
        onOpenInfo = onOpenInfo,
        onOpenSettings = onOpenSettings,
        onOpenCalibration = onOpenCalibration,
        onOpenDebug = onOpenDebug,
        locationGranted = locationGranted,
        onRequestLocation = onRequestLocation,
        onOpenLocationSettings = onOpenLocationSettings,
    )
}

@Composable
fun WorkoutScreen(
    state: WorkoutUiState,
    actions: WorkoutActions,
    planActions: WorkoutPlanActions = WorkoutPlanActions(),
    onOpenInfo: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenCalibration: () -> Unit = {},
    onOpenDebug: () -> Unit = {},
    locationGranted: Boolean = true,
    onRequestLocation: () -> Unit = {},
    onOpenLocationSettings: () -> Unit = {},
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("workout_screen"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            ScreenHeader(
                title = stringResource(R.string.nav_workout),
                onInfo = onOpenInfo,
                onInfoLongClick = onOpenDebug,
                onSettings = onOpenSettings,
            )
        }
        val active = state.active
        if (active != null) {
            activeItems(active, actions)
        } else {
            idleItems(
                state = state,
                actions = actions,
                planActions = planActions,
                onOpenCalibration = onOpenCalibration,
                locationGranted = locationGranted,
                onRequestLocation = onRequestLocation,
                onOpenLocationSettings = onOpenLocationSettings,
            )
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.activeItems(
    active: ActiveWorkoutUi,
    actions: WorkoutActions,
) {
    item(key = "active_metrics") { ActiveWorkoutCard(active) }
    item(key = "active_lap") { CurrentLapCard(active, onLap = actions.onLap) }
    item(key = "active_chart") {
        SectionCard(title = stringResource(R.string.workout_chart_title)) {
            WorkoutChart(active.chart)
        }
    }
    if (active.laps.isNotEmpty()) {
        item(key = "active_laps") { LapsCard(laps = active.laps) }
    }
    item(key = "active_controls") { ActiveControls(paused = active.paused, actions = actions) }
}

@Suppress("LongParameterList")
private fun androidx.compose.foundation.lazy.LazyListScope.idleItems(
    state: WorkoutUiState,
    actions: WorkoutActions,
    planActions: WorkoutPlanActions,
    onOpenCalibration: () -> Unit,
    locationGranted: Boolean,
    onRequestLocation: () -> Unit,
    onOpenLocationSettings: () -> Unit,
) {
    state.failure?.let { failure ->
        item(key = "failure") { FailureCard(failure) }
    }
    item(key = "start") {
        StartWorkoutCard(
            state = state,
            planActions = planActions,
            onOpenCalibration = onOpenCalibration,
            onStart = actions.onStart,
            locationGranted = locationGranted,
            onRequestLocation = onRequestLocation,
            onOpenLocationSettings = onOpenLocationSettings,
        )
    }
    item(key = "history_title") {
        Text(
            text = stringResource(R.string.workout_history_title),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = 4.dp, start = 4.dp),
        )
    }
    if (state.history.isEmpty()) {
        item(key = "history_empty") {
            Text(
                text = stringResource(R.string.workout_history_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp).testTag("workout_history_empty"),
            )
        }
    }
    items(items = state.history, key = { it.id }) { item ->
        HistoryCard(item = item, onClick = { actions.onOpenSession(item.id) })
    }
}

@Composable
private fun ActiveWorkoutCard(active: ActiveWorkoutUi) {
    val locale = currentLocale()
    SectionCard(modifier = Modifier.testTag("workout_active")) {
        Text(
            text = formatDuration(active.elapsedMs),
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().testTag("workout_time"),
        )
        if (active.paused) {
            Text(
                text = stringResource(R.string.workout_paused_badge),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().testTag("workout_paused"),
            )
        }
        Spacer(Modifier.height(12.dp))
        ActiveMetricTiles(active = active, locale = locale)
    }
}

@Composable
private fun ActiveMetricTiles(
    active: ActiveWorkoutUi,
    locale: Locale,
) {
    MetricRow(
        firstValue = stringResource(DesignR.string.unit_km, formatDecimal(active.distanceKm, locale)),
        firstLabel = stringResource(R.string.workout_metric_distance),
        secondValue = formatInt(active.steps, locale),
        secondLabel = stringResource(R.string.workout_metric_steps),
    )
    Spacer(Modifier.height(8.dp))
    MetricRow(
        firstValue = stringResource(R.string.workout_unit_kmh, formatDecimal(active.speedKmh, locale)),
        firstLabel = stringResource(R.string.workout_metric_speed),
        secondValue = stringResource(R.string.workout_unit_spm, formatInt(active.cadenceSpm, locale)),
        secondLabel = stringResource(R.string.workout_metric_cadence),
    )
    Spacer(Modifier.height(8.dp))
    MetricRow(
        firstValue =
            stringResource(
                R.string.workout_unit_mpm,
                formatDecimal(active.metersPerMinute, locale, decimals = 0),
            ),
        firstLabel = stringResource(R.string.workout_metric_meters_per_minute),
        secondValue =
            stringResource(R.string.workout_unit_kmh, formatDecimal(active.maxSpeedKmh, locale)),
        secondLabel = stringResource(R.string.workout_metric_max_speed),
    )
    Spacer(Modifier.height(8.dp))
    Text(
        text = modeSummary(active.kind, active.lapLengthMeters, locale),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("workout_active_mode"),
    )
    if (active.kind == WorkoutKind.LAPS) {
        Text(
            text =
                stringResource(
                    R.string.workout_auto_lap_state,
                    stringResource(
                        if (active.autoLap) R.string.workout_auto_lap_on else R.string.workout_auto_lap_off,
                    ),
                ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Text(
        text = stringResource(R.string.workout_source, stringResource(active.source.titleRes())),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun MetricRow(
    firstValue: String,
    firstLabel: String,
    secondValue: String,
    secondLabel: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatTile(value = firstValue, label = firstLabel, modifier = Modifier.weight(1f))
        StatTile(value = secondValue, label = secondLabel, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun modeSummary(
    kind: WorkoutKind,
    lapLengthMeters: Float?,
    locale: Locale,
): String =
    if (kind == WorkoutKind.LAPS && lapLengthMeters != null) {
        stringResource(R.string.workout_mode_laps, formatDecimal(lapLengthMeters, locale, decimals = 0))
    } else {
        stringResource(R.string.workout_mode_free)
    }

@Composable
private fun CurrentLapCard(
    active: ActiveWorkoutUi,
    onLap: () -> Unit,
) {
    val locale = currentLocale()
    SectionCard(
        title = stringResource(R.string.workout_current_lap, active.currentLapIndex),
        modifier = Modifier.testTag("workout_current_lap"),
    ) {
        active.goalLaps?.let { goal ->
            Text(
                text =
                    stringResource(
                        R.string.workout_goal_progress,
                        formatInt(active.laps.size, locale),
                        formatInt(goal, locale),
                    ),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("workout_goal_progress"),
            )
            if (active.goalReached) {
                Text(
                    text = stringResource(R.string.workout_goal_reached),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.testTag("workout_goal_reached"),
                )
            }
            Spacer(Modifier.height(4.dp))
        }
        InfoRow(
            title = stringResource(R.string.workout_metric_distance),
            value =
                stringResource(
                    R.string.workout_unit_m,
                    formatDecimal(active.currentLapDistanceMeters, locale, decimals = 0),
                ),
        )
        InfoRow(
            title = stringResource(R.string.workout_metric_duration),
            value = formatDuration(active.currentLapDurationMs),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onLap,
            enabled = !active.paused,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("workout_lap_button"),
        ) {
            Text(stringResource(R.string.workout_lap_button))
        }
    }
}

@Composable
private fun ActiveControls(
    paused: Boolean,
    actions: WorkoutActions,
) {
    var confirmFinish by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedButton(
            onClick = if (paused) actions.onResume else actions.onPause,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("workout_pause_button"),
        ) {
            Text(stringResource(if (paused) R.string.workout_resume else R.string.workout_pause))
        }
        Button(
            onClick = { confirmFinish = true },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("workout_finish_button"),
        ) {
            Text(stringResource(R.string.workout_finish))
        }
    }
    if (confirmFinish) {
        AlertDialog(
            onDismissRequest = { confirmFinish = false },
            title = { Text(stringResource(R.string.workout_finish_confirm_title)) },
            text = { Text(stringResource(R.string.workout_finish_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmFinish = false
                        actions.onFinish()
                    },
                    modifier = Modifier.testTag("workout_finish_confirm"),
                ) {
                    Text(stringResource(R.string.workout_finish))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmFinish = false }) {
                    Text(stringResource(R.string.workout_cancel))
                }
            },
        )
    }
}

@Composable
private fun StartWorkoutCard(
    state: WorkoutUiState,
    planActions: WorkoutPlanActions,
    onOpenCalibration: () -> Unit,
    onStart: () -> Unit,
    locationGranted: Boolean,
    onRequestLocation: () -> Unit,
    onOpenLocationSettings: () -> Unit,
) {
    val locale = currentLocale()
    SectionCard(
        title = stringResource(R.string.workout_start_title),
        modifier = Modifier.testTag("workout_start_card"),
    ) {
        Text(
            text = stringResource(R.string.workout_start_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text =
                stringResource(
                    R.string.workout_step_length,
                    formatDecimal(state.stepLengthCm, locale, decimals = 0),
                ),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag("workout_step_length"),
        )
        Text(
            text = stringResource(R.string.workout_step_length_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onOpenCalibration,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("workout_calibration_button"),
        ) {
            Text(stringResource(R.string.workout_calibration_button))
        }
        Spacer(Modifier.height(16.dp))
        WorkoutPlanSection(state = state, planActions = planActions)
        Spacer(Modifier.height(12.dp))
        RouteOptions(
            state = state,
            planActions = planActions,
            locationGranted = locationGranted,
            onRequestLocation = onRequestLocation,
            onOpenLocationSettings = onOpenLocationSettings,
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onStart,
            enabled = state.canStart,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("workout_start_button"),
        ) {
            Text(stringResource(R.string.workout_start_button))
        }
    }
}

@Composable
private fun FailureCard(failure: TrackingFailure) {
    val messageRes = failureMessageRes(failure)
    SectionCard(modifier = Modifier.testTag("workout_failure")) {
        Text(
            text = stringResource(messageRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@StringRes
private fun failureMessageRes(failure: TrackingFailure): Int =
    when (failure) {
        TrackingFailure.MISSING_PERMISSION -> R.string.workout_failed_permission
        TrackingFailure.NO_SENSOR -> R.string.workout_failed_no_sensor
        TrackingFailure.START_REJECTED -> R.string.workout_failed
    }

@Composable
private fun HistoryCard(
    item: HistoryWorkoutUi,
    onClick: () -> Unit,
) {
    val locale = currentLocale()
    val summary = item.summary
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .testTag("workout_history_${item.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = formatShortDateTime(summary.startedAtEpochMs, locale),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = modeSummary(summary.kind, summary.lapLengthMeters, locale),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            HistoryNumbers(summary = summary, locale = locale)
        }
    }
}

@Composable
private fun HistoryNumbers(
    summary: WorkoutSummaryUi,
    locale: Locale,
) {
    Text(
        text =
            stringResource(DesignR.string.unit_km, formatDecimal(summary.distanceKm, locale)) +
                " · " +
                pluralStringResource(
                    DesignR.plurals.steps_count,
                    summary.steps,
                    formatInt(summary.steps, locale),
                ),
        style = MaterialTheme.typography.bodyMedium,
    )
    Text(
        text =
            formatDuration(summary.durationMs) + " · " +
                stringResource(
                    R.string.workout_unit_kmh,
                    formatDecimal(summary.averageSpeedKmh, locale),
                ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (summary.lapsCount > 0) {
        Text(
            text =
                pluralStringResource(
                    R.plurals.workout_laps_count,
                    summary.lapsCount,
                    formatInt(summary.lapsCount, locale),
                ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun LapsCard(laps: List<WorkoutLapUi>) {
    val locale = currentLocale()
    SectionCard(
        title = stringResource(R.string.workout_laps_title),
        modifier = Modifier.testTag("workout_laps"),
    ) {
        laps.forEach { lap ->
            LapRow(lap = lap, locale = locale)
        }
    }
}

@Composable
private fun LapRow(
    lap: WorkoutLapUi,
    locale: Locale,
) {
    InfoRow(
        title = stringResource(R.string.workout_current_lap, lap.index),
        value =
            stringResource(
                R.string.workout_lap_summary,
                formatDecimal(lap.distanceMeters, locale, decimals = 0),
                formatDuration(lap.durationMs),
            ) +
                " · " +
                stringResource(R.string.workout_lap_speed, formatDecimal(lap.averageSpeedKmh, locale)),
    )
}
