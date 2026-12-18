package com.stopokhod.app.feature.workout

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.stopokhod.app.core.designsystem.components.InfoRow
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatDecimal
import com.stopokhod.app.core.designsystem.formatDistance
import com.stopokhod.app.core.designsystem.formatDuration
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.designsystem.theme.Spacing
import com.stopokhod.app.core.model.DistanceUnit
import com.stopokhod.app.core.model.TrackingFailure
import com.stopokhod.app.core.model.WorkoutPlanSpec
import java.util.Locale

@Composable
internal fun LapMeasureCard(
    measure: LapMeasureUi,
    actions: LapMeasureActions,
    distanceUnit: DistanceUnit = DistanceUnit.KM,
) {
    val locale = currentLocale()
    var confirmCancel by rememberSaveable { mutableStateOf(false) }
    SectionCard(
        title = stringResource(R.string.workout_measure_title),
        modifier = Modifier.testTag("workout_measure_card"),
    ) {
        Text(
            text = stringResource(R.string.workout_measure_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.md))
        LapMeasureMetrics(measure = measure, locale = locale, distanceUnit = distanceUnit)
        Spacer(Modifier.height(Spacing.md))
        LapMeasureButtons(paused = measure.paused, actions = actions, onCancelClick = { confirmCancel = true })
    }
    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text(stringResource(R.string.workout_measure_cancel_confirm_title)) },
            text = { Text(stringResource(R.string.workout_measure_cancel_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmCancel = false
                        actions.onCancel()
                    },
                    modifier = Modifier.testTag("workout_measure_cancel_confirm"),
                ) {
                    Text(stringResource(R.string.workout_measure_cancel_confirm_action))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmCancel = false },
                    modifier = Modifier.testTag("workout_measure_cancel_keep"),
                ) {
                    Text(stringResource(R.string.workout_measure_keep))
                }
            },
        )
    }
}

@Composable
private fun LapMeasureMetrics(
    measure: LapMeasureUi,
    locale: Locale,
    distanceUnit: DistanceUnit,
) {
    Text(
        text = formatDuration(measure.elapsedMs),
        style = MaterialTheme.typography.displaySmall,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().testTag("workout_measure_time"),
    )
    if (measure.paused) {
        Text(
            text = stringResource(R.string.workout_paused_badge),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().testTag("workout_measure_paused"),
        )
    }
    Spacer(Modifier.height(Spacing.md))
    InfoRow(
        title = stringResource(R.string.workout_measure_distance),
        value = formatDistance(measure.distanceMeters, distanceUnit, locale),
    )
    InfoRow(
        title = stringResource(R.string.workout_measure_points),
        value = formatInt(measure.pointCount, locale),
    )
    if (measure.pointCount == 0) {
        Text(
            text = stringResource(R.string.workout_measure_waiting_gps),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("workout_measure_waiting"),
        )
    }
}

@Composable
private fun LapMeasureButtons(
    paused: Boolean,
    actions: LapMeasureActions,
    onCancelClick: () -> Unit,
) {
    OutlinedButton(
        onClick = if (paused) actions.onResume else actions.onPause,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("workout_measure_pause_button"),
    ) {
        Text(stringResource(if (paused) R.string.workout_resume else R.string.workout_pause))
    }
    Spacer(Modifier.height(Spacing.sm))
    Button(
        onClick = actions.onFinish,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("workout_measure_finish_button"),
    ) {
        Text(stringResource(R.string.workout_measure_finish))
    }
    Spacer(Modifier.height(Spacing.xs))
    TextButton(
        onClick = onCancelClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("workout_measure_cancel_button"),
    ) {
        Text(stringResource(R.string.workout_cancel))
    }
}

@Composable
internal fun MeasureFailureCard(
    failure: TrackingFailure,
    onDismiss: () -> Unit,
) {
    SectionCard(modifier = Modifier.testTag("workout_measure_failure")) {
        Text(
            text =
                stringResource(
                    when (failure) {
                        TrackingFailure.MISSING_PERMISSION -> R.string.workout_measure_failed_permission
                        else -> R.string.workout_measure_failed
                    },
                ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("workout_measure_failure_dismiss"),
        ) {
            Text(stringResource(R.string.workout_measure_ok))
        }
    }
}

@Composable
internal fun LapMeasureResultDialog(
    measure: LapMeasureUi,
    currentLapLength: Float?,
    actions: LapMeasureActions,
    distanceUnit: DistanceUnit = DistanceUnit.KM,
) {
    val measured = measure.resultDistanceMeters ?: return
    AlertDialog(
        onDismissRequest = actions.onDiscard,
        modifier = Modifier.testTag("workout_measure_result_dialog"),
        title = { Text(stringResource(R.string.workout_measure_result_title)) },
        text = {
            LapMeasureResultBody(
                measured = measured,
                currentLapLength = currentLapLength,
                durationMs = measure.resultDurationMs,
                canApply = measure.canApply,
                distanceUnit = distanceUnit,
            )
        },
        confirmButton = {
            if (measure.canApply) {
                TextButton(
                    onClick = actions.onApply,
                    modifier = Modifier.testTag("workout_measure_apply"),
                ) {
                    Text(stringResource(R.string.workout_measure_apply))
                }
            } else {
                TextButton(
                    onClick = actions.onDiscard,
                    modifier = Modifier.testTag("workout_measure_apply"),
                ) {
                    Text(stringResource(R.string.workout_measure_ok))
                }
            }
        },
        dismissButton = {
            if (measure.canApply) {
                TextButton(
                    onClick = actions.onDiscard,
                    modifier = Modifier.testTag("workout_measure_discard"),
                ) {
                    Text(stringResource(R.string.workout_measure_discard))
                }
            }
        },
    )
}

@Composable
private fun LapMeasureResultBody(
    measured: Float,
    currentLapLength: Float?,
    durationMs: Long,
    canApply: Boolean,
    distanceUnit: DistanceUnit,
) {
    val locale = currentLocale()
    Column {
        Text(
            text =
                stringResource(
                    R.string.workout_measure_result_body,
                    formatDistance(measured, distanceUnit, locale),
                    formatDistance(currentLapLength ?: 0f, distanceUnit, locale),
                ),
            modifier = Modifier.testTag("workout_measure_result_body"),
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text =
                stringResource(
                    R.string.workout_measure_result_duration,
                    formatDuration(durationMs),
                ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!canApply) {
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text =
                    stringResource(
                        R.string.workout_measure_out_of_range,
                        formatInt(WorkoutPlanSpec.LapLengthRange.start.toInt(), locale),
                        formatInt(WorkoutPlanSpec.LapLengthRange.endInclusive.toInt(), locale),
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("workout_measure_out_of_range"),
            )
        }
    }
}
