package com.stopokhod.app.feature.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutPlanSpec

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WorkoutPlanSection(
    state: WorkoutUiState,
    planActions: WorkoutPlanActions,
) {
    Text(
        text = stringResource(R.string.workout_kind_title),
        style = MaterialTheme.typography.titleSmall,
    )
    Spacer(Modifier.height(4.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = state.kind == WorkoutKind.FREE,
            onClick = { planActions.onKindSelect(WorkoutKind.FREE) },
            label = { Text(stringResource(R.string.workout_kind_free)) },
            modifier = Modifier.testTag("workout_mode_free"),
        )
        FilterChip(
            selected = state.kind == WorkoutKind.LAPS,
            onClick = { planActions.onKindSelect(WorkoutKind.LAPS) },
            label = { Text(stringResource(R.string.workout_kind_laps)) },
            modifier = Modifier.testTag("workout_mode_laps"),
        )
    }
    Spacer(Modifier.height(8.dp))
    if (state.kind == WorkoutKind.LAPS) {
        LapsPlanFields(state = state, planActions = planActions)
    } else {
        Text(
            text = stringResource(R.string.workout_kind_free_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LapsPlanFields(
    state: WorkoutUiState,
    planActions: WorkoutPlanActions,
) {
    Text(
        text = stringResource(R.string.workout_kind_laps_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LapLengthField(
            state = state,
            onLapLengthChange = planActions.onLapLengthChange,
            modifier = Modifier.weight(1f),
        )
        GoalLapsField(
            state = state,
            onGoalLapsChange = planActions.onGoalLapsChange,
            modifier = Modifier.weight(1f),
        )
    }
    if (!state.goalLapsInvalid) {
        Text(
            text = stringResource(R.string.workout_goal_laps_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(Modifier.height(8.dp))
    AutoLapRow(checked = state.autoLap, onAutoLapChange = planActions.onAutoLapChange)
}

@Composable
private fun LapLengthField(
    state: WorkoutUiState,
    onLapLengthChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = currentLocale()
    Column(modifier = modifier) {
        OutlinedTextField(
            value = state.lapLengthInput,
            onValueChange = onLapLengthChange,
            label = { Text(stringResource(R.string.workout_lap_length_label)) },
            isError = state.lapLengthInvalid,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag("workout_lap_length_input"),
        )
        if (state.lapLengthInvalid) {
            Text(
                text =
                    stringResource(
                        R.string.workout_lap_length_error,
                        formatInt(WorkoutPlanSpec.LapLengthRange.start.toInt(), locale),
                        formatInt(WorkoutPlanSpec.LapLengthRange.endInclusive.toInt(), locale),
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("workout_lap_length_error"),
            )
        }
    }
}

@Composable
private fun AutoLapRow(
    checked: Boolean,
    onAutoLapChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.workout_auto_lap_label),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onAutoLapChange,
            modifier = Modifier.testTag("workout_auto_lap_switch"),
        )
    }
}

@Composable
private fun GoalLapsField(
    state: WorkoutUiState,
    onGoalLapsChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = currentLocale()
    Column(modifier = modifier) {
        OutlinedTextField(
            value = state.goalLapsInput,
            onValueChange = onGoalLapsChange,
            label = { Text(stringResource(R.string.workout_goal_laps_label)) },
            isError = state.goalLapsInvalid,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag("workout_goal_laps_input"),
        )
        if (state.goalLapsInvalid) {
            Text(
                text =
                    stringResource(
                        R.string.workout_goal_laps_error,
                        formatInt(WorkoutPlanSpec.GoalLapsRange.first, locale),
                        formatInt(WorkoutPlanSpec.GoalLapsRange.last, locale),
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("workout_goal_laps_error"),
            )
        }
    }
}

/** Options of route recording and GPS-based distance/speed for the start card. */
@Composable
internal fun RouteOptions(
    state: WorkoutUiState,
    planActions: WorkoutPlanActions,
    locationGranted: Boolean,
    onRequestLocation: () -> Unit,
    onOpenLocationSettings: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.workout_route_label),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = state.recordRoute,
            onCheckedChange = planActions.onRecordRouteChange,
            modifier = Modifier.testTag("workout_record_route_switch"),
        )
    }
    if (!state.recordRoute) return
    Text(
        text = stringResource(R.string.workout_route_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (!locationGranted) {
        LocationPermissionNotice(
            onRequestLocation = onRequestLocation,
            onOpenLocationSettings = onOpenLocationSettings,
        )
    }
    if (state.kind == WorkoutKind.FREE) {
        GpsDistanceSwitch(state = state, onUseGpsDistanceChange = planActions.onUseGpsDistanceChange)
    } else {
        Text(
            text = stringResource(R.string.workout_gps_laps_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LocationPermissionNotice(
    onRequestLocation: () -> Unit,
    onOpenLocationSettings: () -> Unit,
) {
    Text(
        text = stringResource(R.string.workout_location_needed),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(top = 4.dp),
    )
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(
            onClick = onRequestLocation,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("workout_location_permission_button"),
        ) {
            NoticeButtonText(stringResource(R.string.action_grant_location))
        }
        OutlinedButton(
            onClick = onOpenLocationSettings,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("workout_location_settings_button"),
        ) {
            NoticeButtonText(stringResource(R.string.action_open_settings))
        }
    }
}

@Composable
private fun NoticeButtonText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Normal,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun GpsDistanceSwitch(
    state: WorkoutUiState,
    onUseGpsDistanceChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.workout_gps_distance_label),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = state.useGpsDistance,
            onCheckedChange = onUseGpsDistanceChange,
            modifier = Modifier.testTag("workout_gps_distance_switch"),
        )
    }
    Text(
        text = stringResource(R.string.workout_gps_distance_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
