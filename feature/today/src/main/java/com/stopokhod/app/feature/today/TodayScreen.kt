package com.stopokhod.app.feature.today

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
    onOpenInfo: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDebug: () -> Unit = {},
    onOpenSupport: () -> Unit = {},
    viewModel: TodayViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    var celebrationTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                TodayEvent.GoalReached -> {
                    celebrationTick++
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            }
        }
    }
    TodayScreen(
        state = state,
        celebrationTick = celebrationTick,
        onOpenInfo = onOpenInfo,
        onOpenSettings = onOpenSettings,
        onOpenDebug = onOpenDebug,
        onOpenSupport = onOpenSupport,
        onStartTracking = viewModel::startTracking,
        onStopTracking = viewModel::stopTracking,
        onAddSteps = viewModel::addSteps,
    )
}

@Composable
fun TodayScreen(
    state: TodayUiState,
    celebrationTick: Int = 0,
    onOpenInfo: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenDebug: () -> Unit = {},
    onOpenSupport: () -> Unit = {},
    onStartTracking: () -> Unit,
    onStopTracking: () -> Unit,
    onAddSteps: (Int) -> Unit = {},
) {
    val locale = currentLocale()
    val progressDescription = stringResource(R.string.today_progress_a11y, state.percent)
    val fontScale = LocalDensity.current.fontScale
    val ringSize = if (fontScale > LARGE_FONT_THRESHOLD) 300.dp else 240.dp
    val celebrationScale = remember { Animatable(1f) }
    LaunchedEffect(celebrationTick) {
        if (celebrationTick > 0) {
            celebrationScale.snapTo(CELEBRATION_START_SCALE)
            celebrationScale.animateTo(1f, animationSpec = tween(durationMillis = CELEBRATION_DURATION_MS))
        }
    }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .testTag("today_screen")
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
    ) {
        ScreenHeader(
            title = stringResource(R.string.nav_today),
            onInfo = onOpenInfo,
            onInfoLongClick = onOpenDebug,
            onSettings = onOpenSettings,
        )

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
                if (state.goalReached) {
                    Text(
                        text = stringResource(R.string.today_goal_reached),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier =
                            Modifier
                                .graphicsLayer {
                                    scaleX = celebrationScale.value
                                    scaleY = celebrationScale.value
                                }.testTag("today_goal_reached"),
                    )
                }
            }
        }

        if (state.streakDays > 0) {
            Spacer(Modifier.height(12.dp))
            Text(
                text =
                    pluralStringResource(
                        R.plurals.today_streak_days,
                        state.streakDays,
                        state.streakDays,
                    ),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.secondary,
                modifier =
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .testTag("today_streak"),
            )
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

        Spacer(Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.today_history_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("today_history_note"),
        )

        Spacer(Modifier.height(16.dp))

        DebugStepsSection(onAddSteps = onAddSteps)

        Spacer(Modifier.height(16.dp))

        SupportProjectButton(onClick = onOpenSupport)
    }
}

@Composable
private fun SupportProjectButton(onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("today_support"),
    ) {
        Icon(imageVector = Icons.Filled.Favorite, contentDescription = null)
        Spacer(Modifier.size(8.dp))
        Text(stringResource(R.string.today_support))
    }
}

private const val LARGE_FONT_THRESHOLD = 1.5f
private const val CELEBRATION_START_SCALE = 1.35f
private const val CELEBRATION_DURATION_MS = 600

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
