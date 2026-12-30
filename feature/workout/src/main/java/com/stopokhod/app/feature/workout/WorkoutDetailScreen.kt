package com.stopokhod.app.feature.workout

import androidx.annotation.StringRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.stopokhod.app.core.designsystem.components.InfoRow
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.components.TaggedSnackbarHost
import com.stopokhod.app.core.designsystem.components.WideInfoRow
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatDecimal
import com.stopokhod.app.core.designsystem.formatDistance
import com.stopokhod.app.core.designsystem.formatDuration
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.designsystem.formatShortDateTime
import com.stopokhod.app.core.designsystem.theme.Spacing
import com.stopokhod.app.core.designsystem.titleRes
import com.stopokhod.app.core.model.DistanceUnit
import com.stopokhod.app.core.model.RouteTransport
import com.stopokhod.app.core.model.WorkoutKind
import java.util.Locale
import kotlin.math.abs
import com.stopokhod.app.core.designsystem.R as DesignR

private const val SWIPE_COMMIT_FRACTION = 0.3f
private const val SWIPE_COMMIT_VELOCITY_DP = 380f
private const val SWIPE_EDGE_RESISTANCE = 0.25f
private const val SWIPE_OUT_MS = 180
private const val SWIPE_IN_MS = 220
private const val HINT_MIN_PROGRESS = 0.02f
private const val HINT_FADE_RANGE = 0.25f

/** Remembers the chart bounds so horizontal drags starting on the chart never page through sessions. */
private class ChartDragGuard {
    private var chartBounds: Rect? = null
    private var listCoordinates: LayoutCoordinates? = null
    var startedInChart: Boolean = false
        private set

    fun onListPlaced(coordinates: LayoutCoordinates) {
        listCoordinates = coordinates
    }

    fun onChartPlaced(coordinates: LayoutCoordinates) {
        chartBounds = coordinates.boundsInRoot()
    }

    fun clearChart() {
        chartBounds = null
    }

    fun onDragStarted(position: Offset) {
        val root = listCoordinates?.let { it.localToRoot(position) }
        startedInChart = root != null && chartBounds?.contains(root) == true
    }

    fun reset() {
        startedInChart = false
    }
}

/** Follow-finger horizontal swipe state that slides the current page out and the next one in. */
private class DetailSwipeState {
    var offset by mutableFloatStateOf(0f)
    var widthPx by mutableIntStateOf(0)
    var animating by mutableStateOf(false)
    private var pendingDirection by mutableIntStateOf(0)

    val progress: Float
        get() = if (widthPx > 0) (abs(offset) / widthPx).coerceIn(0f, 1f) else 0f

    val goingNext: Boolean
        get() = offset < 0f

    fun onDrag(
        delta: Float,
        detail: WorkoutDetailUi,
    ) {
        if (animating || widthPx == 0) return
        val allowed = (delta < 0 && detail.hasNext) || (delta > 0 && detail.hasPrevious)
        val scaled = if (allowed) delta else delta * SWIPE_EDGE_RESISTANCE
        val max = widthPx.toFloat()
        offset = (offset + scaled).coerceIn(-max, max)
    }

    suspend fun settle(
        detail: WorkoutDetailUi,
        velocity: Float,
        commitVelocityPx: Float,
        onPrevious: () -> Unit,
        onNext: () -> Unit,
    ) {
        if (animating) return
        val width = widthPx.toFloat()
        if (width <= 0f) return
        val threshold = width * SWIPE_COMMIT_FRACTION
        val intent =
            when {
                velocity <= -commitVelocityPx || offset <= -threshold -> 1
                velocity >= commitVelocityPx || offset >= threshold -> -1
                else -> 0
            }
        val canCommit =
            (intent == 1 && detail.hasNext) || (intent == -1 && detail.hasPrevious)
        animating = true
        if (canCommit) {
            animate(
                initialValue = offset,
                targetValue = -intent * width,
                animationSpec = tween(SWIPE_OUT_MS, easing = FastOutSlowInEasing),
            ) { value, _ ->
                offset = value
            }
            pendingDirection = intent
            if (intent == 1) onNext() else onPrevious()
        } else {
            animate(
                initialValue = offset,
                targetValue = 0f,
                animationSpec =
                    spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
            ) { value, _ ->
                offset = value
            }
            animating = false
        }
    }

    suspend fun onDetailChanged() {
        val direction = pendingDirection
        if (direction == 0) return
        pendingDirection = 0
        offset = direction * widthPx.toFloat()
        animate(
            initialValue = offset,
            targetValue = 0f,
            animationSpec = tween(SWIPE_IN_MS, easing = FastOutSlowInEasing),
        ) { value, _ ->
            offset = value
        }
        animating = false
    }
}

@Composable
private fun RevealHint(
    state: DetailSwipeState,
    detail: WorkoutDetailUi,
    previousLabel: String,
    nextLabel: String,
) {
    val progress = state.progress
    if (progress <= HINT_MIN_PROGRESS) return
    val next = state.goingNext
    val available = if (next) detail.hasNext else detail.hasPrevious
    if (!available) return
    val alpha = ((progress - HINT_MIN_PROGRESS) / HINT_FADE_RANGE).coerceIn(0f, 1f)
    Box(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        contentAlignment = if (next) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.graphicsLayer { this.alpha = alpha },
        ) {
            if (!next) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = if (next) nextLabel else previousLabel,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (next) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Saved workout: summary numbers, distance/speed chart and the lap list. */
@Suppress("LongMethod", "LongParameterList", "CyclomaticComplexMethod")
@Composable
fun WorkoutDetailScreen(
    detail: WorkoutDetailUi,
    onBack: () -> Unit,
    onOpenRoute: (Long) -> Unit = {},
    onDelete: () -> Unit = {},
    onRename: (String) -> Unit = {},
    onPrevious: () -> Unit = {},
    onNext: () -> Unit = {},
    deleteFailed: Boolean = false,
    renameFailed: Boolean = false,
    distanceUnit: DistanceUnit = DistanceUnit.KM,
    onDistanceUnitChange: (DistanceUnit) -> Unit = {},
    distanceUnitSaveFailed: Boolean = false,
) {
    val locale = currentLocale()
    val summary = detail.summary
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var renameOpen by rememberSaveable { mutableStateOf(false) }
    var speedUnit by rememberSaveable { mutableStateOf(SpeedUnit.KMH) }
    val previousLabel = stringResource(R.string.workout_detail_previous)
    val nextLabel = stringResource(R.string.workout_detail_next)
    val snackbarHostState = remember { SnackbarHostState() }
    val deleteError = stringResource(R.string.workout_trash_error)
    LaunchedEffect(deleteFailed) {
        if (deleteFailed) snackbarHostState.showSnackbar(deleteError)
    }
    val swipeState = remember { DetailSwipeState() }
    val currentDetail by rememberUpdatedState(detail)
    val currentOnPrevious by rememberUpdatedState(onPrevious)
    val currentOnNext by rememberUpdatedState(onNext)
    val density = LocalDensity.current
    val commitVelocity = with(density) { SWIPE_COMMIT_VELOCITY_DP.dp.toPx() }
    val dragGuard = remember { ChartDragGuard() }
    val dragState =
        rememberDraggableState { delta ->
            if (!dragGuard.startedInChart) swipeState.onDrag(delta, currentDetail)
        }
    LaunchedEffect(detail.id) { swipeState.onDetailChanged() }
    val listState = rememberLazyListState()
    LaunchedEffect(detail.id) { listState.scrollToItem(0) }
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .onSizeChanged { swipeState.widthPx = it.width },
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                WorkoutDetailHeader(
                    title = summary.name ?: stringResource(R.string.workout_detail_title),
                    onBack = onBack,
                    onRenameClick = { renameOpen = true },
                    onTrashClick = { confirmDelete = true },
                )
            }
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                RevealHint(swipeState, detail, previousLabel, nextLabel)
                Surface(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer { translationX = swipeState.offset },
                    color = MaterialTheme.colorScheme.background,
                ) {
                    LazyColumn(
                        state = listState,
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .testTag("workout_detail")
                                .onGloballyPositioned { dragGuard.onListPlaced(it) }
                                .draggable(
                                    state = dragState,
                                    orientation = Orientation.Horizontal,
                                    enabled = detail.hasPrevious || detail.hasNext,
                                    onDragStarted = { position -> dragGuard.onDragStarted(position) },
                                    onDragStopped = { velocity ->
                                        if (dragGuard.startedInChart) {
                                            dragGuard.reset()
                                        } else {
                                            swipeState.settle(
                                                detail = currentDetail,
                                                velocity = velocity,
                                                commitVelocityPx = commitVelocity,
                                                onPrevious = { currentOnPrevious() },
                                                onNext = { currentOnNext() },
                                            )
                                        }
                                    },
                                ).semantics {
                                    customActions =
                                        buildList {
                                            if (detail.hasPrevious) {
                                                add(
                                                    CustomAccessibilityAction(previousLabel) {
                                                        onPrevious()
                                                        true
                                                    },
                                                )
                                            }
                                            if (detail.hasNext) {
                                                add(
                                                    CustomAccessibilityAction(nextLabel) {
                                                        onNext()
                                                        true
                                                    },
                                                )
                                            }
                                        }
                                },
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (renameFailed) {
                            item(key = "rename_error") {
                                DetailError(R.string.workout_rename_error, "workout_detail_rename_error")
                            }
                        }
                        if (distanceUnitSaveFailed) {
                            item(key = "units_error") {
                                DetailError(
                                    R.string.workout_units_save_failed,
                                    "workout_units_error",
                                )
                            }
                        }
                        item(key = "date") {
                            Text(
                                text = formatShortDateTime(summary.startedAtEpochMs, locale),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                        item(key = "summary") {
                            DetailSummaryCard(
                                summary = summary,
                                locale = locale,
                                speedUnit = speedUnit,
                                distanceUnit = distanceUnit,
                                onSpeedUnitChange = { speedUnit = it },
                                onDistanceUnitChange = onDistanceUnitChange,
                            )
                        }
                        if (summary.hasRoute) {
                            item(key = "route") {
                                ShowRouteButton(
                                    summary = summary,
                                    distanceUnit = distanceUnit,
                                    onClick = { onOpenRoute(detail.id) },
                                )
                            }
                        }
                        if (detail.stops.isNotEmpty()) {
                            item(key = "stops_header") {
                                Text(
                                    text = stringResource(R.string.workout_stops_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.padding(start = 4.dp, top = 4.dp).testTag("workout_stops"),
                                )
                            }
                            items(
                                items = detail.stops,
                                key = { "stop_${it.index}" },
                                contentType = { "workout_stop" },
                            ) { stop ->
                                WorkoutStopRow(stop = stop, distanceUnit = distanceUnit)
                            }
                        }
                        if (summary.motionValidated || summary.motionAverageMps2 > 0f || summary.hasRoute) {
                            item(key = "motion") {
                                MotionSummaryCard(summary = summary, locale = locale, distanceUnit = distanceUnit)
                            }
                        }
                        item(key = "chart") {
                            DisposableEffect(Unit) { onDispose { dragGuard.clearChart() } }
                            SectionCard(
                                title = stringResource(R.string.workout_chart_title),
                                modifier = Modifier.onGloballyPositioned { dragGuard.onChartPlaced(it) },
                            ) {
                                WorkoutChart(detail.chart, speedUnit = speedUnit, distanceUnit = distanceUnit)
                            }
                        }
                        if (detail.laps.isNotEmpty()) {
                            item(key = "laps_header") {
                                Text(
                                    text =
                                        stringResource(
                                            if (summary.kind == WorkoutKind.FREE) {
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
                                items = detail.laps,
                                key = { it.index },
                                contentType = { "workout_lap" },
                            ) { lap ->
                                LapCardRow(
                                    lap = lap,
                                    speedUnit = speedUnit,
                                    distanceUnit = distanceUnit,
                                    kind = summary.kind,
                                )
                            }
                        }
                    }
                }
            }
        }
        TaggedSnackbarHost(
            hostState = snackbarHostState,
            tag = "workout_delete_error",
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
        )
    }
    if (confirmDelete) {
        TrashWorkoutDialog(
            confirmTag = "workout_detail_trash_confirm",
            cancelTag = "workout_detail_trash_cancel",
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false },
        )
    }
    if (renameOpen) {
        RenameWorkoutDialog(
            initialName = summary.name,
            onSave = { name ->
                renameOpen = false
                onRename(name)
            },
            onDismiss = { renameOpen = false },
        )
    }
}

@Composable
private fun WorkoutDetailHeader(
    title: String,
    onBack: () -> Unit,
    onRenameClick: () -> Unit,
    onTrashClick: () -> Unit,
) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    ScreenHeader(
        title = title,
        onBack = onBack,
        trailing = {
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.testTag("workout_detail_menu"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.workout_detail_more),
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.workout_rename_action)) },
                        onClick = {
                            menuOpen = false
                            onRenameClick()
                        },
                        modifier = Modifier.testTag("workout_detail_rename"),
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.workout_trash_action),
                                color = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = {
                            menuOpen = false
                            onTrashClick()
                        },
                        modifier = Modifier.testTag("workout_detail_trash"),
                    )
                }
            }
        },
    )
}

@Composable
private fun DetailError(
    textRes: Int,
    tag: String,
) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(horizontal = 4.dp).testTag(tag),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnitControls(
    distanceUnit: DistanceUnit,
    speedUnit: SpeedUnit,
    onDistanceUnitChange: (DistanceUnit) -> Unit,
    onSpeedUnitChange: (SpeedUnit) -> Unit,
) {
    Text(
        text = stringResource(R.string.workout_units_title),
        style = MaterialTheme.typography.labelLarge,
    )
    Spacer(Modifier.height(Spacing.xs))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = speedUnit == SpeedUnit.KMH,
            onClick = { onSpeedUnitChange(SpeedUnit.KMH) },
            label = { Text(stringResource(R.string.workout_speed_unit_kmh)) },
            modifier = Modifier.testTag("workout_speed_unit_kmh"),
        )
        FilterChip(
            selected = speedUnit == SpeedUnit.SPM,
            onClick = { onSpeedUnitChange(SpeedUnit.SPM) },
            label = { Text(stringResource(R.string.workout_speed_unit_spm)) },
            modifier = Modifier.testTag("workout_speed_unit_spm"),
        )
        FilterChip(
            selected = distanceUnit == DistanceUnit.KM,
            onClick = { onDistanceUnitChange(DistanceUnit.KM) },
            label = { Text(stringResource(R.string.workout_distance_unit_km)) },
            modifier = Modifier.testTag("workout_distance_unit_km"),
        )
        FilterChip(
            selected = distanceUnit == DistanceUnit.METERS,
            onClick = { onDistanceUnitChange(DistanceUnit.METERS) },
            label = { Text(stringResource(R.string.workout_distance_unit_m)) },
            modifier = Modifier.testTag("workout_distance_unit_m"),
        )
    }
    Spacer(Modifier.height(Spacing.sm))
}

@Suppress("LongParameterList")
@Composable
private fun DetailSummaryCard(
    summary: WorkoutSummaryUi,
    locale: Locale,
    speedUnit: SpeedUnit,
    distanceUnit: DistanceUnit,
    onSpeedUnitChange: (SpeedUnit) -> Unit,
    onDistanceUnitChange: (DistanceUnit) -> Unit,
) {
    SectionCard(modifier = Modifier.testTag("workout_detail_summary")) {
        UnitControls(
            distanceUnit = distanceUnit,
            speedUnit = speedUnit,
            onDistanceUnitChange = onDistanceUnitChange,
            onSpeedUnitChange = onSpeedUnitChange,
        )
        DetailMetaRows(summary = summary, locale = locale)
        DetailResultRows(
            summary = summary,
            locale = locale,
            speedUnit = speedUnit,
            distanceUnit = distanceUnit,
        )
    }
}

@Suppress("LongMethod")
@Composable
private fun DetailMetaRows(
    summary: WorkoutSummaryUi,
    locale: Locale,
) {
    InfoRow(
        title = stringResource(R.string.workout_kind_title),
        value =
            if (summary.kind == WorkoutKind.LAPS && summary.lapLengthMeters != null) {
                stringResource(
                    R.string.workout_mode_laps,
                    formatDecimal(summary.lapLengthMeters, locale, decimals = 0),
                )
            } else {
                stringResource(R.string.workout_mode_free)
            },
    )
    InfoRow(
        title = stringResource(R.string.workout_metric_duration),
        value = formatDuration(summary.durationMs),
    )
    InfoRow(
        title = stringResource(R.string.workout_metric_steps),
        value =
            pluralStringResource(
                DesignR.plurals.steps_count,
                summary.steps,
                formatInt(summary.steps, locale),
            ),
    )
    if (summary.hasRoute || summary.transport != RouteTransport.UNKNOWN) {
        InfoRow(
            title = stringResource(R.string.workout_transport_label),
            value = transportText(summary.transport),
        )
    }
    if (summary.vehicleSuspected || summary.transport == RouteTransport.CAR) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.testTag("workout_detail_vehicle"),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_route_vehicle),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.workout_vehicle_suspected),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else if (summary.transport == RouteTransport.BIKE) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.testTag("workout_detail_bicycle"),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_route_bicycle),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.workout_transport_bike),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun transportText(transport: RouteTransport): String =
    stringResource(
        when (transport) {
            RouteTransport.WALK -> R.string.workout_transport_walk
            RouteTransport.BIKE -> R.string.workout_transport_bike
            RouteTransport.CAR -> R.string.workout_transport_car
            RouteTransport.UNKNOWN -> R.string.workout_transport_unknown
        },
    )

@Composable
private fun MotionValueRow(
    @StringRes titleRes: Int,
    value: Float,
    locale: Locale,
) {
    InfoRow(
        title = stringResource(titleRes),
        value =
            stringResource(
                R.string.workout_unit_mps2,
                formatDecimal(value, locale, decimals = 2),
            ),
    )
}

@Composable
private fun WorkoutStopRow(
    stop: WorkoutStopUi,
    distanceUnit: DistanceUnit,
) {
    val locale = currentLocale()
    SectionCard(modifier = Modifier.testTag("workout_stop_${stop.index}")) {
        InfoRow(
            title = stringResource(R.string.workout_stop_summary, formatDuration(stop.durationMs)),
            value =
                stringResource(
                    R.string.workout_route_summary_pair,
                    pluralStringResource(
                        DesignR.plurals.steps_count,
                        stop.steps,
                        formatInt(stop.steps, locale),
                    ),
                    formatDistance(stop.distanceMeters, distanceUnit, locale),
                ),
        )
    }
}

@Composable
private fun MotionSummaryCard(
    summary: WorkoutSummaryUi,
    locale: Locale,
    distanceUnit: DistanceUnit,
) {
    SectionCard(
        title = stringResource(R.string.workout_motion_title),
        modifier = Modifier.testTag("workout_motion"),
    ) {
        if (!summary.motionValidated && summary.motionAverageMps2 <= 0f && summary.motionPeakMps2 <= 0f) {
            Text(
                text = stringResource(R.string.workout_motion_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("workout_motion_unavailable"),
            )
        } else {
            MotionValueRow(
                titleRes = R.string.workout_motion_average,
                value = summary.motionAverageMps2,
                locale = locale,
            )
            MotionValueRow(
                titleRes = R.string.workout_motion_peak,
                value = summary.motionPeakMps2,
                locale = locale,
            )
            InfoRow(
                title = stringResource(R.string.workout_motion_peaks),
                value = formatInt(summary.motionPeakCount, locale),
            )
            if (summary.motionLateralPeakMps2 > 0f) {
                MotionValueRow(
                    titleRes = R.string.workout_motion_lateral,
                    value = summary.motionLateralPeakMps2,
                    locale = locale,
                )
            }
            if (summary.motionValidated) {
                InfoRow(
                    title = stringResource(R.string.workout_gps_motion_confirmed_title),
                    value = formatDistance(summary.motionConfirmedDistanceMeters, distanceUnit, locale),
                )
                if (summary.motionUnconfirmedDistanceMeters > 0f) {
                    InfoRow(
                        title = stringResource(R.string.workout_gps_motion_unconfirmed_title),
                        value = formatDistance(summary.motionUnconfirmedDistanceMeters, distanceUnit, locale),
                    )
                }
                if (summary.motionConfirmedGapMs > 0L) {
                    InfoRow(
                        title = stringResource(R.string.workout_gps_gap_confirmed_title),
                        value = formatDuration(summary.motionConfirmedGapMs),
                    )
                }
            }
        }
    }
}

@Composable
private fun SpeedInfoRows(
    summary: WorkoutSummaryUi,
    locale: Locale,
    speedUnit: SpeedUnit,
) {
    InfoRow(
        title = stringResource(R.string.workout_metric_avg_speed),
        value =
            speedValue(
                speedKmh = summary.averageSpeedKmh,
                cadenceSpm = summary.averageCadenceSpm,
                speedUnit = speedUnit,
                locale = locale,
            ),
    )
    InfoRow(
        title = stringResource(R.string.workout_metric_max_speed),
        value =
            speedValue(
                speedKmh = summary.maxSpeedKmh,
                cadenceSpm = summary.maxCadenceSpm,
                speedUnit = speedUnit,
                locale = locale,
            ),
    )
}

@Composable
private fun ShowRouteButton(
    summary: WorkoutSummaryUi,
    distanceUnit: DistanceUnit,
    onClick: () -> Unit,
) {
    val locale = currentLocale()
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag("workout_show_route_button"),
    ) {
        Text(
            stringResource(
                R.string.workout_route_button_length,
                formatDistance(summary.routeLengthMeters, distanceUnit, locale),
            ),
        )
    }
}

@Composable
private fun speedValue(
    speedKmh: Float,
    cadenceSpm: Int,
    speedUnit: SpeedUnit,
    locale: Locale,
): String =
    when (speedUnit) {
        SpeedUnit.KMH -> stringResource(R.string.workout_unit_kmh, formatDecimal(speedKmh, locale))
        SpeedUnit.SPM -> stringResource(R.string.workout_unit_spm, formatInt(cadenceSpm, locale))
    }

@Composable
private fun distanceSourceText(summary: WorkoutSummaryUi): String =
    if (summary.usesGpsDistance) {
        stringResource(R.string.workout_distance_gps)
    } else {
        stringResource(R.string.workout_distance_steps)
    }

@Suppress("LongParameterList")
@Composable
private fun DetailResultRows(
    summary: WorkoutSummaryUi,
    locale: Locale,
    speedUnit: SpeedUnit,
    distanceUnit: DistanceUnit,
) {
    InfoRow(
        title = stringResource(R.string.workout_metric_distance),
        value = formatDistance(summary.distanceMeters, distanceUnit, locale),
    )
    if (summary.kind != WorkoutKind.LAPS) {
        InfoRow(
            title = stringResource(R.string.workout_distance_source),
            value = distanceSourceText(summary),
        )
    }
    SpeedInfoRows(summary = summary, locale = locale, speedUnit = speedUnit)
    if (summary.lapsCount > 0 || summary.goalLaps != null) {
        val completedLaps =
            pluralStringResource(
                if (summary.kind == WorkoutKind.FREE) {
                    R.plurals.workout_stages_count
                } else {
                    R.plurals.workout_laps_count
                },
                summary.lapsCount,
                formatInt(summary.lapsCount, locale),
            )
        InfoRow(
            title =
                stringResource(
                    if (summary.kind == WorkoutKind.FREE) {
                        R.string.workout_metric_stages
                    } else {
                        R.string.workout_metric_laps
                    },
                ),
            value =
                if (summary.goalLaps != null) {
                    stringResource(
                        R.string.workout_laps_progress,
                        formatInt(summary.lapsCount, locale),
                        formatInt(summary.goalLaps, locale),
                    )
                } else {
                    completedLaps
                },
        )
    }
    summary.source?.let { source ->
        WideInfoRow(
            title = stringResource(R.string.workout_source_title),
            value = stringResource(source.titleRes()),
        )
    }
}
