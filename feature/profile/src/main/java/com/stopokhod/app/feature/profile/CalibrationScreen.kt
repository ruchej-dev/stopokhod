package com.stopokhod.app.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.core.designsystem.components.InfoRow
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatDecimal
import com.stopokhod.app.core.designsystem.formatDuration
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.designsystem.theme.Spacing
import com.stopokhod.app.core.model.CalibrateStepLength
import com.stopokhod.app.core.model.TrackingFailure

/** User events of the calibration screen, grouped to keep the screen signature small. */
data class CalibrationActions(
    val onDistanceChange: (String) -> Unit = {},
    val onStartRound: () -> Unit = {},
    val onFinishRound: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onReset: () -> Unit = {},
)

@Composable
fun CalibrationRoute(
    onBack: () -> Unit,
    viewModel: CalibrationViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val actions =
        remember(viewModel) {
            CalibrationActions(
                onDistanceChange = viewModel::onDistanceChange,
                onStartRound = viewModel::startRound,
                onFinishRound = viewModel::finishRound,
                onSave = viewModel::saveCalibration,
                onReset = viewModel::resetCalibration,
            )
        }
    CalibrationScreen(state = state, actions = actions, onBack = onBack)
}

@Composable
fun CalibrationScreen(
    state: CalibrationUiState,
    actions: CalibrationActions,
    onBack: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .testTag("calibration_screen")
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
    ) {
        ScreenHeader(
            title = stringResource(R.string.calibration_title),
            onBack = onBack,
        )
        Text(
            text = stringResource(R.string.calibration_intro),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.md))
        CurrentLengthCard(state = state, onReset = actions.onReset)
        Spacer(Modifier.height(Spacing.md))
        if (state.running) {
            RunningCard(state = state, onFinish = actions.onFinishRound)
        } else {
            InputCard(state = state, actions = actions)
        }
        StatusMessages(state = state)
        if (state.rounds.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.md))
            RoundsCard(state = state, onSave = actions.onSave)
        }
    }
}

@Composable
private fun CurrentLengthCard(
    state: CalibrationUiState,
    onReset: () -> Unit,
) {
    val locale = currentLocale()
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    SectionCard(modifier = Modifier.testTag("calibration_current")) {
        InfoRow(
            title = stringResource(R.string.calibration_current),
            value =
                stringResource(
                    com.stopokhod.app.core.designsystem.R.string.unit_cm,
                    formatDecimal(state.currentStepLengthCm, locale, decimals = 1),
                ),
        )
        Text(
            text =
                stringResource(
                    R.string.calibration_default,
                    formatDecimal(state.defaultStepLengthCm, locale, decimals = 0),
                ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.sm))
        OutlinedButton(
            onClick = { confirmReset = true },
            enabled = !state.isDefault && !state.running,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("calibration_reset_button"),
        ) {
            Text(stringResource(R.string.calibration_reset))
        }
    }
    if (confirmReset) {
        ResetConfirmDialog(
            defaultStepLengthCm = state.defaultStepLengthCm,
            locale = locale,
            onConfirm = {
                confirmReset = false
                onReset()
            },
            onDismiss = { confirmReset = false },
        )
    }
}

@Composable
private fun ResetConfirmDialog(
    defaultStepLengthCm: Float,
    locale: java.util.Locale,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.calibration_reset_confirm_title)) },
        text = {
            Text(
                stringResource(
                    R.string.calibration_reset_confirm_body,
                    formatDecimal(defaultStepLengthCm, locale, decimals = 0),
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("calibration_reset_confirm")) {
                Text(stringResource(R.string.calibration_reset))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun RunningCard(
    state: CalibrationUiState,
    onFinish: () -> Unit,
) {
    val locale = currentLocale()
    SectionCard(
        title = stringResource(R.string.calibration_running_title),
        modifier = Modifier.testTag("calibration_running"),
    ) {
        Text(
            text =
                stringResource(
                    R.string.calibration_running_steps,
                    formatInt(state.runSteps, locale),
                ),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("calibration_run_steps"),
        )
        Text(
            text = stringResource(R.string.calibration_running_time, formatDuration(state.runElapsedMs)),
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(Spacing.sm))
        Text(
            text = stringResource(R.string.calibration_running_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.md))
        Button(
            onClick = onFinish,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("calibration_finish_button"),
        ) {
            Text(stringResource(R.string.calibration_finish))
        }
    }
}

@Composable
private fun InputCard(
    state: CalibrationUiState,
    actions: CalibrationActions,
) {
    val locale = currentLocale()
    val range = CalibrateStepLength.DistanceRange
    SectionCard {
        OutlinedTextField(
            value = state.distanceInput,
            onValueChange = actions.onDistanceChange,
            label = { Text(stringResource(R.string.calibration_distance_label)) },
            isError = state.distanceInvalid,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth().testTag("calibration_distance_input"),
        )
        if (state.distanceInvalid) {
            Text(
                text =
                    stringResource(
                        R.string.calibration_distance_error,
                        formatInt(range.start.toInt(), locale),
                        formatInt(range.endInclusive.toInt(), locale),
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("calibration_distance_error"),
            )
        }
        Spacer(Modifier.height(Spacing.md))
        Button(
            onClick = actions.onStartRound,
            enabled = !state.distanceInvalid && state.distanceInput.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("calibration_start_button"),
        ) {
            Text(stringResource(R.string.calibration_start))
        }
    }
}

@Composable
private fun StatusMessages(state: CalibrationUiState) {
    val locale = currentLocale()
    val error = state.error
    if (error != null) {
        Spacer(Modifier.height(Spacing.md))
        Text(
            text = errorMessage(error, locale),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("calibration_error"),
        )
    }
    if (state.saved) {
        Spacer(Modifier.height(Spacing.md))
        Text(
            text =
                stringResource(
                    R.string.calibration_saved,
                    formatDecimal(state.summary?.stepLengthCm ?: state.currentStepLengthCm, locale, decimals = 1),
                ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.testTag("calibration_saved"),
        )
    }
    if (state.resetDone) {
        Spacer(Modifier.height(Spacing.md))
        Text(
            text =
                stringResource(
                    R.string.calibration_reset_done,
                    formatDecimal(state.defaultStepLengthCm, locale, decimals = 0),
                ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.testTag("calibration_reset_done"),
        )
    }
}

@Composable
private fun errorMessage(
    error: CalibrationError,
    locale: java.util.Locale,
): String =
    when (error) {
        CalibrationError.NoSteps -> {
            stringResource(R.string.calibration_error_no_steps)
        }

        is CalibrationError.OutOfRange -> {
            stringResource(
                R.string.calibration_error_out_of_range,
                formatDecimal(error.stepLengthCm, locale, decimals = 1),
                formatInt(CalibrateStepLength.DistanceRange.start.toInt(), locale),
                formatInt(CalibrateStepLength.DistanceRange.endInclusive.toInt(), locale),
            )
        }

        is CalibrationError.Failed -> {
            when (error.reason) {
                TrackingFailure.MISSING_PERMISSION -> stringResource(R.string.calibration_error_permission)
                TrackingFailure.NO_SENSOR -> stringResource(R.string.calibration_error_no_sensor)
                TrackingFailure.START_REJECTED -> stringResource(R.string.calibration_error_failed)
            }
        }

        CalibrationError.SaveFailed -> {
            stringResource(R.string.calibration_error_save)
        }
    }

@Composable
private fun RoundsCard(
    state: CalibrationUiState,
    onSave: () -> Unit,
) {
    val locale = currentLocale()
    SectionCard(
        title = stringResource(R.string.calibration_rounds_title),
        modifier = Modifier.testTag("calibration_rounds"),
    ) {
        state.rounds.forEach { round ->
            Text(
                text =
                    pluralStringResource(
                        R.plurals.calibration_round_item,
                        round.steps,
                        round.index,
                        formatDecimal(round.distanceMeters, locale, decimals = 0),
                        formatInt(round.steps, locale),
                        formatDecimal(round.stepLengthCm, locale, decimals = 1),
                    ),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        val summary = state.summary
        if (summary != null) {
            RoundSummaryBlock(summary = summary, locale = locale, onSave = onSave)
        } else {
            Text(
                text = stringResource(R.string.calibration_min_rounds, state.minRounds),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RoundSummaryBlock(
    summary: CalibrationSummaryUi,
    locale: java.util.Locale,
    onSave: () -> Unit,
) {
    Text(
        text =
            stringResource(
                R.string.calibration_summary,
                formatDecimal(summary.stepLengthCm, locale, decimals = 1),
                formatDecimal(summary.spreadPercent, locale, decimals = 1),
            ),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.testTag("calibration_summary"),
    )
    Text(
        text =
            pluralStringResource(
                R.plurals.calibration_summary_rounds,
                summary.rounds,
                summary.rounds,
            ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(Spacing.md))
    Button(
        onClick = onSave,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("calibration_save_button"),
    ) {
        Text(stringResource(R.string.calibration_save))
    }
}
