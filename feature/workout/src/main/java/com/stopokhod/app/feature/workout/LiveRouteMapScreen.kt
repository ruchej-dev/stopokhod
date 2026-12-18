package com.stopokhod.app.feature.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatDistance
import com.stopokhod.app.core.designsystem.formatDuration
import com.stopokhod.app.core.designsystem.theme.Spacing

@Composable
fun LiveRouteMapRoute(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit = {},
    viewModel: LiveRouteMapViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LiveRouteMapScreen(
        state = state,
        onBack = onBack,
        onOpenSettings = onOpenSettings,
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
                onToggleLap = viewModel::onToggleLap,
            ),
    )
}

@Composable
fun LiveRouteMapScreen(
    state: RouteMapUiState,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit = {},
    actions: RouteMapActions = RouteMapActions(),
) {
    val locale = currentLocale()
    val mapDescription = stringResource(R.string.route_map_a11y)
    Column(modifier = Modifier.fillMaxSize().testTag("live_route_map_screen")) {
        Box(Modifier.padding(horizontal = 20.dp)) {
            ScreenHeader(
                title = stringResource(R.string.live_route_map_title),
                onBack = onBack,
            )
        }
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                text =
                    stringResource(
                        R.string.live_route_map_stats,
                        formatDistance(state.routeLengthMeters, state.distanceUnit, locale),
                        formatDuration(state.durationMs),
                    ),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f).testTag("live_route_map_stats"),
            )
        }
        if (!state.hasRoute) {
            Text(
                text = stringResource(R.string.live_route_map_waiting),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp).testTag("live_route_map_waiting"),
            )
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
    }
}
