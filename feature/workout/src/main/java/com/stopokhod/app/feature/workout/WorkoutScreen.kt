package com.stopokhod.app.feature.workout

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.core.designsystem.components.HelpSection
import com.stopokhod.app.core.designsystem.components.InfoRow
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.components.StatTile
import com.stopokhod.app.core.designsystem.components.SwitchRow
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatDecimal
import com.stopokhod.app.core.designsystem.formatDistance
import com.stopokhod.app.core.designsystem.formatDuration
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.designsystem.formatShortDateTime
import com.stopokhod.app.core.designsystem.theme.Dimensions
import com.stopokhod.app.core.designsystem.theme.Spacing
import com.stopokhod.app.core.designsystem.titleRes
import com.stopokhod.app.core.model.DistanceUnit
import com.stopokhod.app.core.model.RouteTransport
import com.stopokhod.app.core.model.TrackingFailure
import com.stopokhod.app.core.model.WorkoutAdvisory
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutPlanSpec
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
    val onOpenHistory: () -> Unit = {},
    val onCloseHistory: () -> Unit = {},
    val onHistoryPrevMonth: () -> Unit = {},
    val onHistoryNextMonth: () -> Unit = {},
    val onSelectHistoryDate: (java.time.LocalDate) -> Unit = {},
    val onOpenLiveRoute: () -> Unit = {},
)

/** User events of the standalone GPS lap measurement card and result dialog. */
data class LapMeasureActions(
    val onStart: () -> Unit = {},
    val onPause: () -> Unit = {},
    val onResume: () -> Unit = {},
    val onFinish: () -> Unit = {},
    val onCancel: () -> Unit = {},
    val onApply: () -> Unit = {},
    val onDiscard: () -> Unit = {},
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

@Suppress("LongMethod")
@Composable
fun WorkoutRoute(
    locationGranted: Boolean = true,
    onRequestLocation: () -> Unit = {},
    onOpenLocationSettings: () -> Unit = {},
    onOpenRoute: (Long) -> Unit = {},
    onOpenLiveRoute: () -> Unit = {},
    viewModel: WorkoutViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val detail = state.detail
    if (detail != null) {
        WorkoutDetailScreen(
            detail = detail,
            onBack = viewModel::closeSession,
            onPrevious = viewModel::showPreviousSession,
            onNext = viewModel::showNextSession,
            onOpenRoute = onOpenRoute,
            onDelete = { viewModel.deleteSession(detail.id) },
            onRename = { name -> viewModel.renameSession(detail.id, name) },
            deleteFailed = state.trashFailed,
            renameFailed = state.renameFailed,
            distanceUnit = state.distanceUnit,
            onDistanceUnitChange = viewModel::setDistanceUnit,
            distanceUnitSaveFailed = state.distanceUnitSaveFailed,
        )
        return
    }
    val historyScreen = state.historyScreen
    if (historyScreen != null) {
        WorkoutHistoryScreen(
            state = historyScreen,
            distanceUnit = state.distanceUnit,
            onBack = viewModel::closeHistory,
            onPrevMonth = viewModel::showPreviousHistoryMonth,
            onNextMonth = viewModel::showNextHistoryMonth,
            onSelectDate = viewModel::selectHistoryDate,
            onOpenSession = viewModel::openSession,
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
                onOpenHistory = viewModel::openHistory,
                onCloseHistory = viewModel::closeHistory,
                onHistoryPrevMonth = viewModel::showPreviousHistoryMonth,
                onHistoryNextMonth = viewModel::showNextHistoryMonth,
                onSelectHistoryDate = viewModel::selectHistoryDate,
                onOpenLiveRoute = onOpenLiveRoute,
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
    val measureActions =
        remember(viewModel) {
            LapMeasureActions(
                onStart = viewModel::startLapMeasurement,
                onPause = viewModel::pauseLapMeasurement,
                onResume = viewModel::resumeLapMeasurement,
                onFinish = viewModel::finishLapMeasurement,
                onCancel = viewModel::cancelLapMeasurement,
                onApply = viewModel::applyMeasuredLapLength,
                onDiscard = viewModel::discardLapMeasurement,
            )
        }
    WorkoutScreen(
        state = state,
        actions = actions,
        planActions = planActions,
        measureActions = measureActions,
        locationGranted = locationGranted,
        onRequestLocation = onRequestLocation,
        onOpenLocationSettings = onOpenLocationSettings,
        onAddTestRoutes = viewModel::addTestRoutes,
    )
}

@Suppress("LongMethod")
@Composable
fun WorkoutScreen(
    state: WorkoutUiState,
    actions: WorkoutActions,
    planActions: WorkoutPlanActions = WorkoutPlanActions(),
    measureActions: LapMeasureActions = LapMeasureActions(),
    locationGranted: Boolean = true,
    onRequestLocation: () -> Unit = {},
    onOpenLocationSettings: () -> Unit = {},
    onAddTestRoutes: () -> Unit = {},
    showDebugRoutes: Boolean = true,
) {
    val active = state.active
    val measure = state.measure
    var controlsHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val bottomPadding =
        if (active != null) {
            with(density) { controlsHeightPx.toDp() } + Spacing.md
        } else {
            Spacing.xxl
        }
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("workout_screen"),
            contentPadding =
                PaddingValues(
                    start = Dimensions.screenHorizontal,
                    end = Dimensions.screenHorizontal,
                    bottom = bottomPadding,
                ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item(key = "header") {
                ScreenHeader(title = stringResource(R.string.nav_workout))
            }
            if (showDebugRoutes) {
                item(key = "debug_routes") { DebugRouteSection(onAddTestRoutes = onAddTestRoutes) }
            }
            when {
                active != null -> {
                    activeItems(active, actions, state.distanceUnit)
                }

                measure?.active == true -> {
                    item(key = "lap_measure") {
                        LapMeasureCard(measure = measure, actions = measureActions, distanceUnit = state.distanceUnit)
                    }
                }

                else -> {
                    idleItems(
                        state = state,
                        actions = actions,
                        planActions = planActions,
                        measureActions = measureActions,
                        locationGranted = locationGranted,
                        onRequestLocation = onRequestLocation,
                        onOpenLocationSettings = onOpenLocationSettings,
                    )
                }
            }
        }
        if (active != null) {
            ActiveControls(
                paused = active.paused,
                actions = actions,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .onSizeChanged { size -> controlsHeightPx = size.height },
            )
        }
        if (measure?.resultDistanceMeters != null) {
            LapMeasureResultDialog(
                measure = measure,
                distanceUnit = state.distanceUnit,
                currentLapLength =
                    state.lapLengthInput
                        .toFloatOrNull()
                        ?.takeIf { it in com.stopokhod.app.core.model.WorkoutPlanSpec.LapLengthRange }
                        ?: state.savedLapLengthMeters,
                actions = measureActions,
            )
        }
    }
}

private fun LazyListScope.activeItems(
    active: ActiveWorkoutUi,
    actions: WorkoutActions,
    distanceUnit: DistanceUnit,
) {
    active.advisory?.let { advisory ->
        item(key = "active_advisory") {
            WorkoutAdvisoryCard(advisory = advisory, onPause = actions.onPause)
        }
    }
    item(key = "active_metrics") { ActiveWorkoutCard(active, distanceUnit, onOpenLiveRoute = actions.onOpenLiveRoute) }
    item(key = "active_lap") { CurrentLapCard(active, onLap = actions.onLap, distanceUnit = distanceUnit) }
    item(key = "active_chart") {
        SectionCard(title = stringResource(R.string.workout_chart_title)) {
            WorkoutChart(active.chart, distanceUnit = distanceUnit)
        }
    }
    if (active.laps.isNotEmpty()) {
        item(key = "active_laps_header") {
            Text(
                text =
                    stringResource(
                        if (active.kind == WorkoutKind.FREE) {
                            R.string.workout_stages_title
                        } else {
                            R.string.workout_laps_title
                        },
                    ),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp).testTag("workout_laps"),
            )
        }
        items(
            items = active.laps,
            key = { "active_lap_${it.index}" },
            contentType = { "active_lap" },
        ) { lap ->
            LapCardRow(lap = lap, distanceUnit = distanceUnit, kind = active.kind)
        }
    }
}

@Composable
private fun WorkoutAdvisoryCard(
    advisory: WorkoutAdvisory,
    onPause: () -> Unit,
) {
    val rest = advisory == WorkoutAdvisory.REST_OFFER_PAUSE
    SectionCard(modifier = Modifier.testTag(if (rest) "workout_advisory_rest" else "workout_advisory_sensor")) {
        Text(
            text =
                stringResource(
                    if (rest) R.string.workout_rest_warning else R.string.workout_sensor_silent_warning,
                ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (rest) {
            Spacer(Modifier.height(Spacing.sm))
            Button(
                onClick = onPause,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("workout_advisory_pause"),
            ) {
                Text(stringResource(R.string.workout_pause))
            }
        }
    }
}

@Suppress("LongMethod", "LongParameterList")
private fun LazyListScope.idleItems(
    state: WorkoutUiState,
    actions: WorkoutActions,
    planActions: WorkoutPlanActions,
    measureActions: LapMeasureActions,
    locationGranted: Boolean,
    onRequestLocation: () -> Unit,
    onOpenLocationSettings: () -> Unit,
) {
    state.failure?.let { failure ->
        item(key = "failure") { FailureCard(failure) }
    }
    state.measure?.failure?.let { failure ->
        item(key = "measure_failure") {
            MeasureFailureCard(failure = failure, onDismiss = measureActions.onDiscard)
        }
    }
    item(key = "start") {
        StartWorkoutCard(
            state = state,
            planActions = planActions,
            onStart = actions.onStart,
            onMeasure = measureActions.onStart,
            locationGranted = locationGranted,
            onRequestLocation = onRequestLocation,
            onOpenLocationSettings = onOpenLocationSettings,
        )
    }
    item(key = "history_title") {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.workout_history_recent_title),
                style = MaterialTheme.typography.titleSmall,
            )
        }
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
    if (state.historyTotal > 0) {
        item(key = "history_all") {
            TextButton(
                onClick = actions.onOpenHistory,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("workout_history_all"),
            ) {
                Text(
                    stringResource(
                        R.string.workout_history_all_button,
                        formatInt(state.historyTotal, currentLocale()),
                    ),
                )
            }
        }
    }
    items(items = state.history, key = { it.id }) { item ->
        HistoryCard(
            item = item,
            distanceUnit = state.distanceUnit,
            onClick = { actions.onOpenSession(item.id) },
        )
    }
}

@Composable
private fun ActiveWorkoutCard(
    active: ActiveWorkoutUi,
    distanceUnit: DistanceUnit,
    onOpenLiveRoute: () -> Unit = {},
) {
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
        Spacer(Modifier.height(Spacing.md))
        ActiveMetricTiles(active = active, distanceUnit = distanceUnit, locale = locale)
        Spacer(Modifier.height(Spacing.md))
        OutlinedButton(
            onClick = onOpenLiveRoute,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("workout_live_map_button"),
        ) {
            Text(stringResource(R.string.live_route_map_title))
        }
    }
}

@Composable
private fun ActiveMetricTiles(
    active: ActiveWorkoutUi,
    distanceUnit: DistanceUnit,
    locale: Locale,
) {
    MetricRow(
        firstValue = formatDistance(active.distanceMeters, distanceUnit, locale),
        firstLabel = stringResource(R.string.workout_metric_distance),
        secondValue = formatInt(active.steps, locale),
        secondLabel = stringResource(R.string.workout_metric_steps),
    )
    Spacer(Modifier.height(Spacing.sm))
    MetricRow(
        firstValue = stringResource(R.string.workout_unit_kmh, formatDecimal(active.speedKmh, locale)),
        firstLabel = stringResource(R.string.workout_metric_speed),
        secondValue = stringResource(R.string.workout_unit_spm, formatInt(active.cadenceSpm, locale)),
        secondLabel = stringResource(R.string.workout_metric_cadence),
    )
    Spacer(Modifier.height(Spacing.sm))
    val modeText = modeSummary(active.kind, active.lapLengthMeters, locale)
    val sourceText = stringResource(R.string.workout_source, stringResource(active.source.titleRes()))
    Text(
        text = stringResource(R.string.workout_route_summary_pair, modeText, sourceText),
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

@Suppress("LongMethod")
@Composable
private fun CurrentLapCard(
    active: ActiveWorkoutUi,
    onLap: () -> Unit,
    distanceUnit: DistanceUnit,
) {
    val locale = currentLocale()
    SectionCard(
        title =
            stringResource(
                if (active.kind == WorkoutKind.FREE) {
                    R.string.workout_current_stage
                } else {
                    R.string.workout_current_lap
                },
                active.currentLapIndex,
            ),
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
            Spacer(Modifier.height(Spacing.xs))
        }
        InfoRow(
            title = stringResource(R.string.workout_metric_distance),
            value = formatDistance(active.currentLapDistanceMeters, distanceUnit, locale),
        )
        InfoRow(
            title = stringResource(R.string.workout_metric_duration),
            value = formatDuration(active.currentLapDurationMs),
        )
        Spacer(Modifier.height(Spacing.sm))
        OutlinedButton(
            onClick = onLap,
            enabled = !active.paused,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("workout_lap_button"),
        ) {
            Text(
                stringResource(
                    if (active.kind == WorkoutKind.FREE) {
                        R.string.workout_stage_button
                    } else {
                        R.string.workout_lap_button
                    },
                ),
            )
        }
    }
}

@Composable
private fun ActiveControls(
    paused: Boolean,
    actions: WorkoutActions,
    modifier: Modifier = Modifier,
) {
    var confirmFinish by rememberSaveable { mutableStateOf(false) }
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimensions.screenHorizontal, vertical = Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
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
    onStart: () -> Unit,
    onMeasure: () -> Unit,
    locationGranted: Boolean,
    onRequestLocation: () -> Unit,
    onOpenLocationSettings: () -> Unit,
) {
    val locale = currentLocale()
    SectionCard(
        title = stringResource(R.string.workout_start_title),
        modifier = Modifier.testTag("workout_start_card"),
        helpSections =
            listOf(
                HelpSection(
                    title = stringResource(R.string.workout_help_modes_title),
                    body = stringResource(R.string.workout_help_modes_body),
                ),
                HelpSection(
                    title = stringResource(R.string.workout_help_laps_title),
                    body = stringResource(R.string.workout_help_laps_body),
                ),
                HelpSection(
                    title = stringResource(R.string.workout_help_gps_title),
                    body = stringResource(R.string.workout_help_gps_body),
                ),
                HelpSection(
                    title = stringResource(R.string.workout_help_sensors_title),
                    body = stringResource(R.string.workout_help_sensors_body),
                ),
            ),
    ) {
        WorkoutPlanSection(
            state = state,
            planActions = planActions,
            onMeasure = onMeasure,
        )
        Spacer(Modifier.height(Spacing.md))
        RouteOptions(state = state, planActions = planActions)
        if (!locationGranted && (state.recordRoute || state.kind == WorkoutKind.LAPS)) {
            Spacer(Modifier.height(Spacing.sm))
            LocationPermissionNotice(
                onRequestLocation = onRequestLocation,
                onOpenLocationSettings = onOpenLocationSettings,
            )
        }
        Spacer(Modifier.height(Spacing.lg))
        Button(
            onClick = onStart,
            enabled = state.canStart,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimensions.touchTarget)
                    .testTag("workout_start_button"),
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
internal fun HistoryCard(
    item: HistoryWorkoutUi,
    distanceUnit: DistanceUnit,
    onClick: () -> Unit,
) {
    val locale = currentLocale()
    val summary = item.summary
    val hasRoutePreview = item.routePreview.points.size > 1
    val openLabel = stringResource(R.string.workout_history_open)
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = openLabel, onClick = onClick)
                .testTag("workout_history_${item.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier =
                Modifier.padding(
                    start = 16.dp,
                    top = 12.dp,
                    bottom = 12.dp,
                    end = if (hasRoutePreview) 12.dp else 16.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = summary.name ?: formatShortDateTime(summary.startedAtEpochMs, locale),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                HistorySubtitle(item = item, locale = locale)
                Spacer(Modifier.height(6.dp))
                HistoryNumbers(summary = summary, distanceUnit = distanceUnit, locale = locale)
            }
            if (hasRoutePreview) {
                Spacer(Modifier.width(12.dp))
                RoutePreviewThumbnail(
                    preview = item.routePreview,
                    modifier = Modifier.testTag("workout_history_route_${item.id}"),
                )
            }
        }
    }
}

@Composable
private fun HistorySubtitle(
    item: HistoryWorkoutUi,
    locale: Locale,
) {
    val summary = item.summary
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (summary.vehicleSuspected || summary.transport == RouteTransport.CAR) {
            Icon(
                painter = painterResource(R.drawable.ic_route_vehicle),
                contentDescription = stringResource(R.string.workout_vehicle_suspected),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp).testTag("workout_history_vehicle_${item.id}"),
            )
        } else if (summary.transport == RouteTransport.BIKE) {
            Icon(
                painter = painterResource(R.drawable.ic_route_bicycle),
                contentDescription = stringResource(R.string.workout_transport_bike),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp).testTag("workout_history_bicycle_${item.id}"),
            )
        }
        Text(
            text =
                if (summary.name != null) {
                    stringResource(
                        R.string.workout_route_summary_pair,
                        formatShortDateTime(summary.startedAtEpochMs, locale),
                        modeSummary(summary.kind, summary.lapLengthMeters, locale),
                    )
                } else {
                    modeSummary(summary.kind, summary.lapLengthMeters, locale)
                },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RoutePreviewThumbnail(
    preview: RoutePreviewUi,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(R.string.workout_history_route_preview)
    val lineColor = MaterialTheme.colorScheme.primary
    val endColor = MaterialTheme.colorScheme.secondary
    Box(
        modifier =
            modifier
                .size(72.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(8.dp)
                    .semantics { contentDescription = description },
        ) {
            val points = preview.points
            if (points.size < 2) return@Canvas
            val path = Path()
            points.forEachIndexed { index, point ->
                val x = point.x * size.width
                val y = point.y * size.height
                if (index == 0 || point.startsNewSegment) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = lineColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            val start = points.first()
            val end = points.last()
            drawCircle(
                color = lineColor,
                radius = 2.5.dp.toPx(),
                center = Offset(start.x * size.width, start.y * size.height),
            )
            drawCircle(
                color = endColor,
                radius = 3.dp.toPx(),
                center = Offset(end.x * size.width, end.y * size.height),
            )
        }
    }
}

@Composable
private fun HistoryNumbers(
    summary: WorkoutSummaryUi,
    distanceUnit: DistanceUnit,
    locale: Locale,
) {
    Text(
        text =
            stringResource(
                R.string.workout_metrics_distance_steps,
                formatDistance(summary.distanceMeters, distanceUnit, locale),
                pluralStringResource(
                    DesignR.plurals.steps_count,
                    summary.steps,
                    formatInt(summary.steps, locale),
                ),
            ),
        style = MaterialTheme.typography.bodyMedium,
    )
    Text(
        text =
            stringResource(
                R.string.workout_metrics_duration_speed,
                formatDuration(summary.durationMs),
                stringResource(
                    R.string.workout_unit_kmh,
                    formatDecimal(summary.averageSpeedKmh, locale),
                ),
            ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (summary.lapsCount > 0) {
        Text(
            text =
                pluralStringResource(
                    if (summary.kind == WorkoutKind.FREE) {
                        R.plurals.workout_stages_count
                    } else {
                        R.plurals.workout_laps_count
                    },
                    summary.lapsCount,
                    formatInt(summary.lapsCount, locale),
                ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Lazy-friendly single lap row; the caller places it in a `LazyColumn` with a stable key. */
@Composable
internal fun LapCardRow(
    lap: WorkoutLapUi,
    speedUnit: SpeedUnit = SpeedUnit.KMH,
    distanceUnit: DistanceUnit = DistanceUnit.KM,
    kind: WorkoutKind = WorkoutKind.LAPS,
) {
    val locale = currentLocale()
    val speedText =
        when (speedUnit) {
            SpeedUnit.KMH -> {
                stringResource(R.string.workout_lap_speed, formatDecimal(lap.averageSpeedKmh, locale))
            }

            SpeedUnit.SPM -> {
                stringResource(R.string.workout_lap_speed_spm, formatInt(lap.averageCadenceSpm, locale))
            }
        }
    SectionCard(modifier = Modifier.testTag("workout_lap_${lap.index}")) {
        InfoRow(
            title =
                stringResource(
                    if (kind == WorkoutKind.FREE) {
                        R.string.workout_current_stage
                    } else {
                        R.string.workout_current_lap
                    },
                    lap.index,
                ),
            value =
                stringResource(
                    R.string.workout_lap_summary,
                    formatDistance(lap.distanceMeters, distanceUnit, locale),
                    stringResource(
                        R.string.workout_metrics_duration_speed,
                        formatDuration(lap.durationMs),
                        speedText,
                    ),
                ),
        )
    }
}
