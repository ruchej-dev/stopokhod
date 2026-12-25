@file:Suppress("TooManyFunctions")

package com.stopokhod.app.feature.workout

import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatDistance
import com.stopokhod.app.core.designsystem.formatDuration
import com.stopokhod.app.core.designsystem.theme.Spacing
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.designsystem.theme.extendedColors
import com.stopokhod.app.core.model.MapProvider
import kotlinx.collections.immutable.persistentListOf
import kotlin.math.roundToInt

/** Callbacks of the route map screen, grouped to keep the screen signature small. */
data class RouteMapActions(
    val onSizeChanged: (Int, Int) -> Unit = { _, _ -> },
    val onPan: (Float, Float) -> Unit = { _, _ -> },
    val onZoom: (Float, Float, Float) -> Unit = { _, _, _ -> },
    val onZoomIn: () -> Unit = {},
    val onZoomOut: () -> Unit = {},
    val onFitRoute: () -> Unit = {},
    val onRetryTiles: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onSaveRoute: (String) -> Unit = {},
    val onSaveKml: (String) -> Unit = {},
    val onToggleOriginalRoute: () -> Unit = {},
    val onToggleLap: (Int) -> Unit = {},
)

@Composable
fun RouteMapRoute(
    sessionId: Long,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: RouteMapViewModel = hiltViewModel(),
) {
    LaunchedEffect(sessionId) { viewModel.load(sessionId) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var pendingGpxName by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingKmlName by rememberSaveable { mutableStateOf<String?>(null) }
    val gpxLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(GPX_MIME_TYPE)) { uri ->
            val name = pendingGpxName
            pendingGpxName = null
            if (uri != null && name != null) viewModel.saveRoute(name, uri.toString())
        }
    val kmlLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(KML_MIME_TYPE)) { uri ->
            val name = pendingKmlName
            pendingKmlName = null
            if (uri != null && name != null) viewModel.saveKml(name, uri.toString())
        }
    RouteMapScreen(
        state = state,
        onBack = onBack,
        actions =
            RouteMapActions(
                onSizeChanged = viewModel::onSizeChanged,
                onPan = viewModel::onPan,
                onZoom = viewModel::onZoom,
                onZoomIn = viewModel::onZoomIn,
                onZoomOut = viewModel::onZoomOut,
                onFitRoute = viewModel::onFitRoute,
                onRetryTiles = viewModel::onRetryTiles,
                onOpenSettings = onOpenSettings,
                onSaveRoute = { name ->
                    pendingGpxName = name
                    gpxLauncher.launch(viewModel.suggestedRouteFileName(name))
                },
                onSaveKml = { name ->
                    pendingKmlName = name
                    kmlLauncher.launch(viewModel.suggestedKmlFileName(name))
                },
                onToggleOriginalRoute = viewModel::onToggleOriginalRoute,
                onToggleLap = viewModel::onToggleLap,
            ),
    )
}

@Suppress("LongMethod")
@Composable
fun RouteMapScreen(
    state: RouteMapUiState,
    onBack: () -> Unit,
    actions: RouteMapActions = RouteMapActions(),
) {
    val locale = currentLocale()
    val mapDescription = stringResource(R.string.route_map_a11y)
    Column(modifier = Modifier.fillMaxSize().testTag("route_map_screen")) {
        Box(Modifier.padding(horizontal = 20.dp)) {
            ScreenHeader(
                title = stringResource(R.string.route_map_title),
                onBack = onBack,
            )
        }
        if (!state.hasRoute && state.sessionLoaded) {
            Text(
                text = stringResource(R.string.route_map_missing),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(20.dp).testTag("route_map_missing"),
            )
            return@Column
        }
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text =
                    stringResource(
                        R.string.route_map_stats,
                        stringResource(
                            R.string.route_map_route_length,
                            formatDistance(state.routeLengthMeters, state.distanceUnit, locale),
                        ),
                        stringResource(R.string.route_map_duration, formatDuration(state.durationMs)),
                    ),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (state.originalRouteAvailable) {
                MapOriginalToggle(
                    state = state,
                    onClick = actions.onToggleOriginalRoute,
                )
            }
        }
        if (state.gapDurationMs > 0L) {
            Text(
                text = stringResource(R.string.route_map_gap_notice, formatDuration(state.gapDurationMs)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp).testTag("route_map_gap_notice"),
            )
        }
        if (state.motionValidated) {
            Text(
                text =
                    stringResource(
                        R.string.workout_gps_motion_confirmed,
                        formatDistance(state.motionConfirmedDistanceMeters, state.distanceUnit, locale),
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp).testTag("route_map_motion_confirmed"),
            )
            if (state.motionUnconfirmedDistanceMeters > 0f) {
                Text(
                    text =
                        stringResource(
                            R.string.workout_gps_motion_unconfirmed,
                            formatDistance(state.motionUnconfirmedDistanceMeters, state.distanceUnit, locale),
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier =
                        Modifier
                            .padding(horizontal = 20.dp, vertical = 2.dp)
                            .testTag("route_map_motion_unconfirmed"),
                )
            }
        }
        if (state.stops.isNotEmpty()) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                state.stops.forEach { stop ->
                    Text(
                        text = stringResource(R.string.workout_stop_summary, formatDuration(stop.durationMs)),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("route_map_stop_${stop.index}"),
                    )
                }
            }
        }
        if (state.laps.size > 1) {
            LapLegendRow(
                state = state,
                palette = lapPalette(),
                onToggleLap = actions.onToggleLap,
            )
        }
        RouteMapViewport(
            state = state,
            actions = actions,
            mapDescription = mapDescription,
            modifier = Modifier.weight(1f),
        )
        RouteMapSharingBar(
            state = state,
            actions = actions,
        )
    }
}

private enum class RouteExportFormat { GPX, KML }

@Composable
private fun RouteMapSharingBar(
    state: RouteMapUiState,
    actions: RouteMapActions,
) {
    val defaultName = stringResource(R.string.route_save_name_default)
    var pendingFormat by rememberSaveable { mutableStateOf<RouteExportFormat?>(null) }
    var routeName by rememberSaveable { mutableStateOf(defaultName) }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RouteLabeledButton(
                text = stringResource(R.string.route_map_save_gpx),
                iconRes = R.drawable.ic_route_save,
                tag = "route_map_save_button",
                onClick = {
                    routeName = defaultName
                    pendingFormat = RouteExportFormat.GPX
                },
            )
            RouteLabeledButton(
                text = stringResource(R.string.route_map_save_kml),
                iconRes = R.drawable.ic_route_save,
                tag = "route_map_save_kml_button",
                onClick = {
                    routeName = defaultName
                    pendingFormat = RouteExportFormat.KML
                },
            )
        }
        RouteSaveMessage(state = state)
    }
    val format = pendingFormat
    if (format != null) {
        RouteSaveDialog(
            name = routeName,
            onNameChange = { routeName = it.take(MAX_ROUTE_NAME_LENGTH) },
            onDismiss = { pendingFormat = null },
            onConfirm = {
                pendingFormat = null
                val name = routeName.trim().ifEmpty { defaultName }
                if (format == RouteExportFormat.GPX) actions.onSaveRoute(name) else actions.onSaveKml(name)
            },
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.RouteLabeledButton(
    text: String,
    iconRes: Int,
    tag: String,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag(tag),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(Spacing.xs))
        Text(text, maxLines = 1)
    }
}

@Composable
private fun RouteSaveMessage(state: RouteMapUiState) {
    state.routeSavedName?.let { savedName ->
        Text(
            text = stringResource(R.string.route_save_success, savedName),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.testTag("route_map_save_success"),
        )
    }
    if (state.routeSaveFailed) {
        Text(
            text = stringResource(R.string.route_save_error),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("route_map_save_error"),
        )
    }
}

@Composable
private fun RouteSaveDialog(
    name: String,
    onNameChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.route_save_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = onNameChange,
                label = { Text(stringResource(R.string.route_save_name_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("route_save_name_input"),
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("route_save_confirm")) {
                Text(stringResource(R.string.route_save_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.workout_cancel))
            }
        },
    )
}

@Composable
internal fun RouteMapViewport(
    state: RouteMapUiState,
    actions: RouteMapActions,
    mapDescription: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .testTag("route_map_canvas")
                .onSizeChanged { size -> actions.onSizeChanged(size.width, size.height) }
                .pointerInput(state.cameraReady) {
                    if (!state.cameraReady) return@pointerInput
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        if (pan.x != 0f || pan.y != 0f) actions.onPan(pan.x, pan.y)
                        if (zoom != 1f && size.width > 0 && size.height > 0) {
                            actions.onZoom(zoom, centroid.x / size.width, centroid.y / size.height)
                        }
                    }
                },
    ) {
        MapCanvas(state = state, description = mapDescription)
        MapNotices(state = state, actions = actions)
        MapControls(
            state = state,
            actions = actions,
            modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
        )
        MapFooter(
            provider = state.provider,
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
        )
    }
}

@Composable
private fun BoxScope.MapNotices(
    state: RouteMapUiState,
    actions: RouteMapActions,
) {
    if (state.missingApiKey) {
        MapNoticeCard(
            text = stringResource(R.string.route_map_api_key_needed),
            textTag = "route_map_api_key_notice_text",
            cardTag = "route_map_api_key_notice",
            buttonText = stringResource(R.string.route_map_open_settings),
            buttonTag = "route_map_open_settings_button",
            onClick = actions.onOpenSettings,
            modifier = Modifier.align(Alignment.Center),
        )
    }
    if (state.loadingTiles && !state.missingApiKey) {
        Row(
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("route_map_loading"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
            )
            Text(
                text = stringResource(R.string.route_map_loading),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
    if (state.offline) {
        MapNoticeCard(
            text = stringResource(R.string.route_map_offline),
            textTag = "route_map_offline_text",
            cardTag = null,
            buttonText = stringResource(R.string.route_map_retry),
            buttonTag = "route_map_retry_button",
            onClick = actions.onRetryTiles,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

@Composable
private fun MapOriginalToggle(
    state: RouteMapUiState,
    onClick: () -> Unit,
) {
    val label = stringResource(R.string.route_map_original_toggle)
    val description = stringResource(R.string.route_map_original_toggle_a11y)
    Row(
        modifier =
            Modifier
                .heightIn(min = 48.dp)
                .toggleable(
                    value = state.showOriginalRoute,
                    role = Role.Switch,
                    onValueChange = { onClick() },
                ).semantics { contentDescription = description }
                .testTag("route_map_original_toggle"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.width(Spacing.xs))
        Switch(checked = state.showOriginalRoute, onCheckedChange = null)
    }
}

@Composable
internal fun lapPalette(): List<Color> = LAP_COLORS.map { it }

@Composable
internal fun LapLegendRow(
    state: RouteMapUiState,
    palette: List<Color>,
    onToggleLap: (Int) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 2.dp)
                .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        state.laps.forEach { lap ->
            val visible = lap.index !in state.hiddenLaps
            val color = palette[Math.floorMod(lap.index - 1, palette.size)]
            FilterChip(
                selected = visible,
                onClick = { onToggleLap(lap.index) },
                label = {
                    Text(
                        stringResource(
                            if (state.usesStages) {
                                R.string.route_map_stage_label
                            } else {
                                R.string.route_map_lap_label
                            },
                            lap.index,
                        ),
                    )
                },
                leadingIcon = {
                    Box(
                        modifier =
                            Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (visible) color else MaterialTheme.colorScheme.outlineVariant),
                    )
                },
                modifier = Modifier.testTag("route_map_lap_${lap.index}"),
            )
        }
    }
}

@Composable
private fun MapCanvas(
    state: RouteMapUiState,
    description: String,
) {
    val palette = lapPalette()
    val routeColor =
        if (state.showOriginalRoute) {
            ORIGINAL_ROUTE_COLOR
        } else {
            MaterialTheme.colorScheme.primary
        }
    val startColor = MaterialTheme.extendedColors.markerStart
    val finishColor = MaterialTheme.extendedColors.markerFinish
    val unconfirmedColor = MaterialTheme.colorScheme.error
    Canvas(Modifier.fillMaxSize().semantics { contentDescription = description }) {
        state.tiles.forEach { tile ->
            val bitmap = tile.bitmap ?: return@forEach
            val left = (tile.leftFraction * size.width).roundToInt()
            val top = (tile.topFraction * size.height).roundToInt()
            val right = (tile.rightFraction * size.width).roundToInt()
            val bottom = (tile.bottomFraction * size.height).roundToInt()
            if (right <= left || bottom <= top) return@forEach
            drawImage(
                image = bitmap,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(bitmap.width, bitmap.height),
                dstOffset = IntOffset(left, top),
                dstSize = IntSize(right - left, bottom - top),
                filterQuality = FilterQuality.Low,
            )
        }
        val points = state.routePoints
        if (points.size >= 2) {
            if (state.laps.size > 1 && !state.showOriginalRoute) {
                drawLapSegments(state, points, palette)
            } else {
                drawRoutePath(
                    points = points,
                    color = routeColor,
                    haloColor = if (state.showOriginalRoute) Color(0xAA000000) else null,
                )
                drawUnconfirmedMotion(points, unconfirmedColor)
            }
            state.stops.forEach { stop ->
                val center = Offset(stop.x * size.width, stop.y * size.height)
                drawCircle(
                    color = startColor.copy(alpha = 0.22f),
                    radius = 12.dp.toPx(),
                    center = center,
                )
                drawCircle(
                    color = startColor,
                    radius = 4.dp.toPx(),
                    center = center,
                )
            }
            val first = points.first()
            val last = points.last()
            drawCircle(startColor, radius = 7.dp.toPx(), center = Offset(first.x * size.width, first.y * size.height))
            drawCircle(finishColor, radius = 7.dp.toPx(), center = Offset(last.x * size.width, last.y * size.height))
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawUnconfirmedMotion(
    points: List<MapPointUi>,
    color: Color,
) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 8.dp.toPx()))
    for (index in 1 until points.size) {
        val previous = points[index - 1]
        val current = points[index]
        if (!current.startsNewSegment && current.motionConfirmed == false) {
            drawLine(
                color = color,
                start = Offset(previous.x * size.width, previous.y * size.height),
                end = Offset(current.x * size.width, current.y * size.height),
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = dash,
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLapSegments(
    state: RouteMapUiState,
    points: List<MapPointUi>,
    palette: List<Color>,
) {
    for (index in 1 until points.size) {
        val current = points[index]
        val previous = points[index - 1]
        val hidden = current.lapIndex in state.hiddenLaps || previous.lapIndex in state.hiddenLaps
        if (current.startsNewSegment || hidden) {
            // A GPS gap or hidden lap has no line between the two points.
        } else {
            val color = palette[Math.floorMod(current.lapIndex - 1, palette.size)]
            drawLine(
                color = color,
                start = Offset(previous.x * size.width, previous.y * size.height),
                end = Offset(current.x * size.width, current.y * size.height),
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRoutePath(
    points: List<MapPointUi>,
    color: Color,
    haloColor: Color? = null,
) {
    val path = Path()
    points.forEachIndexed { index, point ->
        val x = point.x * size.width
        val y = point.y * size.height
        if (index == 0 || point.startsNewSegment) path.moveTo(x, y) else path.lineTo(x, y)
    }
    if (haloColor != null) {
        drawPath(
            path = path,
            color = haloColor,
            style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

@Composable
private fun MapActionText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Normal,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun MapNoticeCard(
    text: String,
    textTag: String,
    cardTag: String?,
    buttonText: String,
    buttonTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .padding(16.dp)
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                .padding(16.dp)
                .let { base -> if (cardTag != null) base.testTag(cardTag) else base },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag(textTag),
        )
        Spacer(Modifier.height(Spacing.sm))
        OutlinedButton(
            onClick = onClick,
            modifier = Modifier.heightIn(min = 48.dp).testTag(buttonTag),
        ) {
            MapActionText(buttonText)
        }
    }
}

@Composable
private fun MapControls(
    state: RouteMapUiState,
    actions: RouteMapActions,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 4.dp,
        ) {
            IconButton(
                onClick = actions.onFitRoute,
                enabled = state.cameraReady,
                modifier = Modifier.testTag("route_map_fit_button"),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_map_fit),
                    contentDescription = stringResource(R.string.route_map_fit),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 4.dp,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = actions.onZoomIn,
                    enabled = state.cameraReady,
                    modifier = Modifier.testTag("route_map_zoom_in_button"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_map_zoom_in),
                        contentDescription = stringResource(R.string.route_map_zoom_in),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                HorizontalDivider(modifier = Modifier.width(32.dp), color = MaterialTheme.colorScheme.outlineVariant)
                IconButton(
                    onClick = actions.onZoomOut,
                    enabled = state.cameraReady,
                    modifier = Modifier.testTag("route_map_zoom_out_button"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_map_zoom_out),
                        contentDescription = stringResource(R.string.route_map_zoom_out),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun MapFooter(
    provider: MapProvider,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .background(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = FOOTER_ALPHA),
                    shape = RoundedCornerShape(topEnd = 8.dp),
                ).padding(horizontal = Spacing.sm, vertical = Spacing.xs),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            LegendDot(
                color = MaterialTheme.extendedColors.markerStart,
                label = stringResource(R.string.route_map_legend_start),
            )
            LegendDot(
                color = MaterialTheme.extendedColors.markerFinish,
                label = stringResource(R.string.route_map_legend_finish),
            )
        }
        Text(
            text = attributionText(provider),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("route_map_attribution"),
        )
    }
}

@Composable
private fun LegendDot(
    color: androidx.compose.ui.graphics.Color,
    label: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier =
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color),
        )
        Spacer(Modifier.width(Spacing.xs))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun attributionText(provider: MapProvider): String =
    when (provider) {
        MapProvider.OPEN_STREET_MAP -> {
            stringResource(R.string.route_map_attribution_osm)
        }

        MapProvider.OPEN_TOPO_MAP -> {
            stringResource(R.string.route_map_attribution_opentopo)
        }

        MapProvider.CARTO_LIGHT, MapProvider.CARTO_DARK -> {
            stringResource(R.string.route_map_attribution_carto)
        }

        MapProvider.GOOGLE_MAPS -> {
            stringResource(R.string.route_map_attribution_google)
        }
    }

/** Slightly red colour so the original (raw) track stands out on both light and dark maps. */
private val ORIGINAL_ROUTE_COLOR = Color(0xFFE53935)

/** High-contrast lap colours visible on light OSM tiles and dark basemaps; no pink/magenta. */
private val LAP_COLORS =
    listOf(
        Color(0xFFEF6C00),
        Color(0xFF1E88E5),
        Color(0xFF43A047),
        Color(0xFF7B1FA2),
        Color(0xFF00ACC1),
        Color(0xFFD32F2F),
    )

/** Edge states of the route map for previews and design review (docs/AGENTS.md §4 rule 20). */
class RouteMapStateProvider : androidx.compose.ui.tooling.preview.PreviewParameterProvider<RouteMapUiState> {
    override val values =
        sequenceOf(
            routeMapPreviewState(offline = false),
            routeMapPreviewState(offline = true),
        )
}

private fun routeMapPreviewState(offline: Boolean) =
    RouteMapUiState(
        sessionLoaded = true,
        hasRoute = true,
        cameraReady = true,
        routePoints =
            persistentListOf(
                MapPointUi(0.2f, 0.7f),
                MapPointUi(0.35f, 0.55f),
                MapPointUi(0.5f, 0.6f),
                MapPointUi(0.65f, 0.4f),
                MapPointUi(0.8f, 0.3f),
            ),
        routeLengthKm = 1.25f,
        durationMs = 900_000L,
        offline = offline,
        showOriginalRoute = offline,
        originalRouteAvailable = true,
    )

@Preview(name = "Route map · light", showBackground = true, widthDp = 360, heightDp = 640)
@Preview(
    name = "Route map · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 640,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Preview(name = "Route map · ru", showBackground = true, widthDp = 360, heightDp = 640, locale = "ru")
@Preview(name = "Route map · font 200%", showBackground = true, widthDp = 360, heightDp = 640, fontScale = 2f)
@Composable
private fun RouteMapScreenPreview(
    @androidx.compose.ui.tooling.preview.PreviewParameter(RouteMapStateProvider::class)
    state: RouteMapUiState,
) {
    StopokhodTheme { RouteMapScreen(state = state, onBack = {}) }
}

private const val GPX_MIME_TYPE = "application/gpx+xml"
private const val KML_MIME_TYPE = "application/vnd.google-earth.kml+xml"
private const val MAX_ROUTE_NAME_LENGTH = 60

private const val FOOTER_ALPHA = 0.88f
