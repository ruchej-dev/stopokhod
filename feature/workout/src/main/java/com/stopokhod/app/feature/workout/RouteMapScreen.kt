package com.stopokhod.app.feature.workout

import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatDecimal
import com.stopokhod.app.core.designsystem.formatDuration
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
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
)

@Composable
fun RouteMapRoute(
    sessionId: Long,
    onBack: () -> Unit,
    viewModel: RouteMapViewModel = hiltViewModel(),
) {
    LaunchedEffect(sessionId) { viewModel.load(sessionId) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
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
            ),
    )
}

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
            ScreenHeader(title = stringResource(R.string.route_map_title), onBack = onBack)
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
        Text(
            text =
                stringResource(R.string.route_map_route_length, formatDecimal(state.routeLengthKm, locale)) +
                    " · " + formatDuration(state.durationMs),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        RouteMapViewport(
            state = state,
            actions = actions,
            mapDescription = mapDescription,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun RouteMapViewport(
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
        if (state.offline) {
            Text(
                text = stringResource(R.string.route_map_offline),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center).padding(16.dp),
            )
        }
        MapControls(
            state = state,
            actions = actions,
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
        )
        MapFooter(
            provider = state.provider,
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
        )
    }
}

@Composable
private fun MapCanvas(
    state: RouteMapUiState,
    description: String,
) {
    val routeColor = MaterialTheme.colorScheme.primary
    val startColor = MaterialTheme.colorScheme.secondary
    val finishColor = MaterialTheme.colorScheme.error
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
            val path = Path()
            points.forEachIndexed { index, point ->
                val x = point.x * size.width
                val y = point.y * size.height
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = routeColor,
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            val first = points.first()
            val last = points.last()
            drawCircle(startColor, radius = 7.dp.toPx(), center = Offset(first.x * size.width, first.y * size.height))
            drawCircle(finishColor, radius = 7.dp.toPx(), center = Offset(last.x * size.width, last.y * size.height))
        }
    }
}

@Composable
private fun MapControls(
    state: RouteMapUiState,
    actions: RouteMapActions,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.End) {
        MapControlButton(
            label = "+",
            description = stringResource(R.string.route_map_zoom_in),
            onClick = actions.onZoomIn,
            enabled = state.cameraReady,
        )
        Spacer(Modifier.height(6.dp))
        MapControlButton(
            label = "−",
            description = stringResource(R.string.route_map_zoom_out),
            onClick = actions.onZoomOut,
            enabled = state.cameraReady,
        )
        Spacer(Modifier.height(6.dp))
        OutlinedButton(
            onClick = actions.onFitRoute,
            enabled = state.cameraReady,
            modifier = Modifier.testTag("route_map_fit_button"),
        ) {
            Text(stringResource(R.string.route_map_fit))
        }
    }
}

@Composable
private fun MapControlButton(
    label: String,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.semantics { contentDescription = description },
    ) {
        Text(label)
    }
}

@Composable
private fun MapFooter(
    provider: MapProvider,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.background(Color(0xCCFFFFFF)).padding(horizontal = 6.dp, vertical = 4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.route_map_legend_start),
                style = MaterialTheme.typography.labelSmall,
                color = Color.Black,
            )
            Text(
                text = stringResource(R.string.route_map_legend_finish),
                style = MaterialTheme.typography.labelSmall,
                color = Color.Black,
            )
        }
        Text(
            text = attributionText(provider),
            style = MaterialTheme.typography.labelSmall,
            color = Color.Black,
            modifier = Modifier.testTag("route_map_attribution"),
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
    }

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
