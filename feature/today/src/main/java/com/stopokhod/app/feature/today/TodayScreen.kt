package com.stopokhod.app.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.core.designsystem.components.ProgressRing
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.components.StatTile
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.descriptionRes
import com.stopokhod.app.core.designsystem.formatDecimal
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.designsystem.statusRes
import com.stopokhod.app.core.designsystem.titleRes
import com.stopokhod.app.core.model.TrackingState
import com.stopokhod.app.core.designsystem.R as DesignR

@Composable
fun TodayRoute(
    onOpenSettings: () -> Unit,
    viewModel: TodayViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    TodayScreen(
        state = state,
        onOpenSettings = onOpenSettings,
        onStartTracking = viewModel::startTracking,
        onStopTracking = viewModel::stopTracking,
        onDebugAddSteps = viewModel::debugAddSteps,
    )
}

@Composable
fun TodayScreen(
    state: TodayUiState,
    onOpenSettings: () -> Unit,
    onStartTracking: () -> Unit,
    onStopTracking: () -> Unit,
    onDebugAddSteps: (Int) -> Unit,
) {
    val locale = currentLocale()
    val progressDescription = stringResource(R.string.today_progress_a11y, state.percent)
    val fontScale = LocalDensity.current.fontScale
    val ringSize = if (fontScale > LARGE_FONT_THRESHOLD) 300.dp else 240.dp

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .testTag("today_screen")
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
    ) {
        ScreenHeader(title = stringResource(R.string.nav_today), onSettings = onOpenSettings)

        Spacer(Modifier.height(8.dp))

        ProgressRing(
            progress = state.progress,
            modifier =
                Modifier
                    .size(ringSize)
                    .align(Alignment.CenterHorizontally)
                    .testTag("today_progress")
                    .semantics(mergeDescendants = true) { contentDescription = progressDescription },
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = formatInt(state.steps, locale),
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("today_steps"),
                )
                Text(
                    text =
                        pluralStringResource(
                            DesignR.plurals.today_goal_of,
                            state.goal.steps,
                            formatInt(state.goal.steps, locale),
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(DesignR.string.percent_value, state.percent),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatTile(
                value = stringResource(DesignR.string.unit_km, formatDecimal(state.distanceKm, locale)),
                label = stringResource(R.string.today_metric_distance),
                modifier = Modifier.weight(1f),
            )
            StatTile(
                value = stringResource(DesignR.string.unit_kcal, formatInt(state.caloriesKcal, locale)),
                label = stringResource(R.string.today_metric_calories),
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(16.dp))

        TrackingCard(
            tracking = state.tracking,
            onStartTracking = onStartTracking,
            onStopTracking = onStopTracking,
        )

        if (BuildConfig.DEBUG) {
            Spacer(Modifier.height(16.dp))
            SectionCard(title = stringResource(R.string.today_debug_title)) {
                Text(
                    text = stringResource(R.string.today_debug_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onDebugAddSteps(500) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.today_debug_add_500)) }
                    OutlinedButton(
                        onClick = { onDebugAddSteps(2_000) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.today_debug_add_2000)) }
                }
            }
        }
    }
}

private const val LARGE_FONT_THRESHOLD = 1.5f

@Composable
private fun TrackingCard(
    tracking: TrackingState,
    onStartTracking: () -> Unit,
    onStopTracking: () -> Unit,
) {
    SectionCard(
        title = stringResource(R.string.today_tracking_title),
        modifier = Modifier.testTag("today_tracking"),
    ) {
        val status =
            if (tracking is TrackingState.Running) {
                stringResource(DesignR.string.tracking_running, stringResource(tracking.source.titleRes()))
            } else {
                stringResource(tracking.statusRes())
            }
        Text(
            text = status,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag("today_tracking_status"),
        )
        Spacer(Modifier.height(4.dp))
        TrackingDetails(
            tracking = tracking,
            onStartTracking = onStartTracking,
            onStopTracking = onStopTracking,
        )
    }
}

@Composable
private fun TrackingDetails(
    tracking: TrackingState,
    onStartTracking: () -> Unit,
    onStopTracking: () -> Unit,
) {
    when (tracking) {
        is TrackingState.Running -> {
            Text(
                text = stringResource(tracking.source.descriptionRes()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            TrackingToggleButton(
                textRes = DesignR.string.action_stop_tracking,
                onClick = onStopTracking,
                outlined = true,
            )
        }

        TrackingState.Stopped -> {
            TrackingBodyText(stringResource(R.string.today_tracking_stopped_body))
            Spacer(Modifier.height(12.dp))
            TrackingToggleButton(DesignR.string.action_start_tracking, onStartTracking)
        }

        is TrackingState.Failed -> {
            Spacer(Modifier.height(12.dp))
            TrackingToggleButton(DesignR.string.action_start_tracking, onStartTracking)
        }

        TrackingState.PermissionRequired -> {
            TrackingBodyText(stringResource(R.string.today_tracking_permission_body))
        }

        TrackingState.NoSensor -> {
            Text(
                text = stringResource(R.string.today_no_sensor),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        TrackingState.Idle -> {
            Unit
        }
    }
}

@Composable
private fun TrackingBodyText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun TrackingToggleButton(
    @androidx.annotation.StringRes textRes: Int,
    onClick: () -> Unit,
    outlined: Boolean = false,
) {
    val modifier =
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("tracking_toggle")
    if (outlined) {
        OutlinedButton(onClick = onClick, modifier = modifier) { Text(stringResource(textRes)) }
    } else {
        Button(onClick = onClick, modifier = modifier) { Text(stringResource(textRes)) }
    }
}
