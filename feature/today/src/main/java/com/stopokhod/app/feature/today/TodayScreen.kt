package com.stopokhod.app.feature.today

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
import com.stopokhod.app.core.designsystem.theme.Dimensions
import com.stopokhod.app.core.designsystem.theme.Spacing
import com.stopokhod.app.core.designsystem.theme.extendedColors
import com.stopokhod.app.core.designsystem.titleRes
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.TrackingState
import com.stopokhod.app.core.designsystem.R as DesignR

@Composable
fun TodayRoute(
    onOpenInfo: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit = {},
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
        onOpenProfile = onOpenProfile,
        onOpenDebug = onOpenDebug,
        onOpenSupport = onOpenSupport,
        onStartTracking = viewModel::startTracking,
        onStopTracking = viewModel::stopTracking,
        onSetTodaySteps = viewModel::setTodaySteps,
        onAddSteps = viewModel::addSteps,
    )
}

@Composable
fun TodayScreen(
    state: TodayUiState,
    celebrationTick: Int = 0,
    onOpenInfo: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onOpenDebug: () -> Unit = {},
    onOpenSupport: () -> Unit = {},
    onStartTracking: () -> Unit,
    onStopTracking: () -> Unit,
    onSetTodaySteps: (Int) -> Unit = {},
    onAddSteps: (Int) -> Unit = {},
    showDebugControls: Boolean = true,
) {
    val locale = currentLocale()
    val progressDescription = stringResource(R.string.today_progress_a11y, state.percent)
    val changeGoalLabel = stringResource(R.string.today_change_goal)
    val fontScale = LocalDensity.current.fontScale
    val ringSize = if (fontScale > LARGE_FONT_THRESHOLD) 300.dp else 240.dp
    val celebrationScale = remember { Animatable(1f) }
    var editingSteps by rememberSaveable { mutableStateOf(false) }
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
                .padding(horizontal = Dimensions.screenHorizontal)
                .padding(bottom = Spacing.xxl),
    ) {
        ScreenHeader(
            title = stringResource(R.string.nav_today),
            onInfo = onOpenInfo,
            onInfoLongClick = onOpenDebug,
            onSettings = onOpenSettings,
        )

        Spacer(Modifier.height(Spacing.sm))

        if (state.debugRecording) {
            DebugRecordingWarning()
            Spacer(Modifier.height(Spacing.md))
        }

        ProgressRing(
            progress = state.progress,
            modifier =
                Modifier
                    .size(ringSize)
                    .align(Alignment.CenterHorizontally)
                    .clickable(role = Role.Button, onClickLabel = changeGoalLabel) { onOpenProfile() }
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
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = stringResource(DesignR.string.percent_value, state.percent),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (state.goalReached) {
                    Text(
                        text = stringResource(R.string.today_goal_reached),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.extendedColors.success,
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
            Spacer(Modifier.height(Spacing.md))
            Text(
                text =
                    pluralStringResource(
                        R.plurals.today_streak_days,
                        state.streakDays,
                        state.streakDays,
                    ),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.extendedColors.success,
                modifier =
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .testTag("today_streak"),
            )
        }

        if (editingSteps) {
            EditTodayStepsCard(
                initialSteps = state.steps,
                locale = locale,
                onCancel = { editingSteps = false },
                onConfirm = { steps ->
                    editingSteps = false
                    onSetTodaySteps(steps)
                },
            )
        } else {
            TextButton(
                onClick = { editingSteps = true },
                modifier = Modifier.align(Alignment.CenterHorizontally).testTag("today_edit_steps"),
            ) {
                Text(stringResource(R.string.today_edit_steps))
            }
        }
        if (state.saveFailed) {
            Text(
                text = stringResource(R.string.today_edit_steps_save_error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier =
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .testTag("today_edit_steps_save_error"),
            )
        }

        Spacer(Modifier.height(Spacing.md))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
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

        Spacer(Modifier.height(Spacing.lg))

        TrackingCard(
            tracking = state.tracking,
            onStartTracking = onStartTracking,
            onStopTracking = onStopTracking,
        )

        if (state.steps == 0) {
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text = stringResource(R.string.today_history_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("today_history_note"),
            )
        }

        if (showDebugControls) {
            Spacer(Modifier.height(Spacing.lg))
            DebugStepsSection(onAddSteps = onAddSteps)
        }

        Spacer(Modifier.height(Spacing.lg))

        SupportProjectButton(onClick = onOpenSupport)
    }
}

@Composable
private fun DebugRecordingWarning() {
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("today_debug_warning"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Column(Modifier.padding(Dimensions.cardPadding)) {
            Text(
                text = stringResource(R.string.today_debug_recording_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = stringResource(R.string.today_debug_recording_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

@Composable
private fun todayStepsError(
    input: String,
    parsed: Int?,
    locale: java.util.Locale,
): String? =
    when {
        input.isEmpty() -> {
            stringResource(R.string.today_edit_steps_error_empty)
        }

        parsed == null || parsed > StepDay.MAX_STEPS_PER_DAY -> {
            stringResource(
                R.string.today_edit_steps_error_range,
                formatInt(StepDay.MAX_STEPS_PER_DAY, locale),
            )
        }

        else -> {
            null
        }
    }

@Composable
private fun EditTodayStepsCard(
    initialSteps: Int,
    locale: java.util.Locale,
    onCancel: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var input by rememberSaveable { mutableStateOf(initialSteps.toString()) }
    val parsed = input.toIntOrNull()
    val error = todayStepsError(input = input, parsed = parsed, locale = locale)
    SectionCard(
        title = stringResource(R.string.today_edit_steps_title),
        modifier = Modifier.testTag("today_edit_steps_card"),
    ) {
        OutlinedTextField(
            value = input,
            onValueChange = { value ->
                input = value.filter(Char::isDigit).take(STEP_INPUT_MAX_DIGITS)
            },
            label = { Text(stringResource(R.string.today_edit_steps_input_label)) },
            singleLine = true,
            isError = error != null,
            supportingText =
                error?.let { message ->
                    {
                        Text(
                            text = message,
                            modifier = Modifier.testTag("today_edit_steps_error"),
                        )
                    }
                },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag("today_edit_steps_input"),
        )
        Spacer(Modifier.height(Spacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.heightIn(min = Dimensions.touchTarget).testTag("today_edit_steps_cancel"),
            ) {
                Text(stringResource(DesignR.string.action_cancel))
            }
            Spacer(Modifier.width(Spacing.sm))
            Button(
                onClick = {
                    val steps = parsed?.takeIf { it in 0..StepDay.MAX_STEPS_PER_DAY }
                    if (steps != null) onConfirm(steps)
                },
                enabled = error == null,
                modifier = Modifier.heightIn(min = Dimensions.touchTarget).testTag("today_edit_steps_save"),
            ) {
                Text(stringResource(DesignR.string.action_save))
            }
        }
    }
}

@Composable
private fun SupportProjectButton(onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = Dimensions.touchTarget)
                .testTag("today_support"),
    ) {
        Icon(imageVector = Icons.Filled.Favorite, contentDescription = null)
        Spacer(Modifier.size(Spacing.sm))
        Text(stringResource(R.string.today_support))
    }
}

private const val LARGE_FONT_THRESHOLD = 1.5f
private const val CELEBRATION_START_SCALE = 1.35f
private const val CELEBRATION_DURATION_MS = 600
private const val STEP_INPUT_MAX_DIGITS = 7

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
                stringResource(tracking.source.titleRes())
            } else {
                stringResource(tracking.statusRes())
            }
        val dotColor =
            when (tracking) {
                is TrackingState.Running -> {
                    MaterialTheme.extendedColors.success
                }

                is TrackingState.Failed, TrackingState.NoSensor, TrackingState.PermissionRequired -> {
                    MaterialTheme.colorScheme.error
                }

                TrackingState.Stopped, TrackingState.Idle -> {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier =
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(dotColor),
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(
                text = status,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.testTag("today_tracking_status"),
            )
        }
        Spacer(Modifier.height(Spacing.xs))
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
            Spacer(Modifier.height(Spacing.md))
            TrackingToggleButton(
                textRes = DesignR.string.action_stop_tracking,
                onClick = onStopTracking,
                outlined = true,
            )
        }

        TrackingState.Stopped -> {
            TrackingBodyText(stringResource(R.string.today_tracking_stopped_body))
            Spacer(Modifier.height(Spacing.md))
            TrackingToggleButton(DesignR.string.action_start_tracking, onStartTracking)
        }

        is TrackingState.Failed -> {
            Spacer(Modifier.height(Spacing.md))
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
            .heightIn(min = Dimensions.touchTarget)
            .testTag("tracking_toggle")
    if (outlined) {
        OutlinedButton(onClick = onClick, modifier = modifier) { Text(stringResource(textRes)) }
    } else {
        Button(onClick = onClick, modifier = modifier) { Text(stringResource(textRes)) }
    }
}
