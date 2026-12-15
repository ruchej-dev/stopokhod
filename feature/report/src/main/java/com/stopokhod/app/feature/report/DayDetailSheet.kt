package com.stopokhod.app.feature.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.stopokhod.app.core.designsystem.components.InfoRow
import com.stopokhod.app.core.designsystem.formatDate
import com.stopokhod.app.core.designsystem.formatDecimal
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.designsystem.theme.Spacing
import com.stopokhod.app.core.model.StepDay
import java.util.Locale
import com.stopokhod.app.core.designsystem.R as DesignR

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DayDetailSheet(
    detail: DayDetail,
    locale: Locale,
    saveFailed: Boolean,
    onSaveSteps: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        DayDetailContent(
            detail = detail,
            locale = locale,
            saveFailed = saveFailed,
            onSaveSteps = onSaveSteps,
            onClose = onDismiss,
        )
    }
}

@Composable
private fun DayDetailContent(
    detail: DayDetail,
    locale: Locale,
    saveFailed: Boolean,
    onSaveSteps: (Int) -> Unit,
    onClose: () -> Unit,
) {
    var editing by rememberSaveable(detail.date) { mutableStateOf(false) }
    var input by rememberSaveable(detail.date) { mutableStateOf("") }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .imePadding()
                .testTag("report_day_sheet")
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
    ) {
        Text(
            text = formatDate(detail.date, locale),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag("report_day_sheet_title"),
        )
        Spacer(Modifier.height(Spacing.sm))
        DayMetrics(detail = detail, locale = locale)
        if (saveFailed) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.report_day_save_error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("report_day_save_error"),
            )
        }
        Spacer(Modifier.height(Spacing.md))
        DayEditSection(
            editing = editing,
            input = input,
            locale = locale,
            onInputChange = { input = it },
            onStartEdit = {
                input = detail.steps.toString()
                editing = true
            },
            onCancel = { editing = false },
            onConfirm = { steps ->
                editing = false
                onSaveSteps(steps)
            },
        )
        Spacer(Modifier.height(Spacing.sm))
        TextButton(
            onClick = onClose,
            modifier = Modifier.fillMaxWidth().testTag("report_day_close"),
        ) {
            Text(stringResource(DesignR.string.action_close))
        }
    }
}

@Composable
private fun DayMetrics(
    detail: DayDetail,
    locale: Locale,
) {
    InfoRow(
        title = stringResource(R.string.report_day_steps),
        value =
            pluralStringResource(
                DesignR.plurals.steps_count,
                detail.steps,
                formatInt(detail.steps, locale),
            ),
        modifier = Modifier.testTag("report_day_sheet_steps"),
    )
    InfoRow(
        title = stringResource(R.string.report_day_distance),
        value = stringResource(DesignR.string.unit_km, formatDecimal(detail.distanceKm, locale)),
        modifier = Modifier.testTag("report_day_sheet_distance"),
    )
    InfoRow(
        title = stringResource(R.string.report_day_calories),
        value = stringResource(DesignR.string.unit_kcal, formatInt(detail.caloriesKcal, locale)),
        modifier = Modifier.testTag("report_day_sheet_calories"),
    )
    InfoRow(
        title = stringResource(R.string.report_day_goal),
        value =
            stringResource(
                R.string.report_day_goal_value,
                detail.percent,
                formatInt(detail.goalSteps, locale),
            ),
        modifier = Modifier.testTag("report_day_sheet_goal"),
    )
}

@Composable
private fun DayEditSection(
    editing: Boolean,
    input: String,
    locale: Locale,
    onInputChange: (String) -> Unit,
    onStartEdit: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    if (editing) {
        DayStepsEditor(
            input = input,
            onInputChange = onInputChange,
            locale = locale,
            onCancel = onCancel,
            onConfirm = onConfirm,
        )
    } else {
        OutlinedButton(
            onClick = onStartEdit,
            modifier = Modifier.fillMaxWidth().testTag("report_day_edit"),
        ) {
            Text(stringResource(R.string.report_day_edit))
        }
    }
}

@Composable
private fun dayStepsError(
    input: String,
    parsed: Int?,
    locale: Locale,
): String? =
    when {
        input.isEmpty() -> {
            stringResource(R.string.report_day_edit_error_empty)
        }

        parsed == null || parsed > StepDay.MAX_STEPS_PER_DAY -> {
            stringResource(
                R.string.report_day_edit_error_range,
                formatInt(StepDay.MAX_STEPS_PER_DAY, locale),
            )
        }

        else -> {
            null
        }
    }

@Composable
private fun DayStepsEditor(
    input: String,
    onInputChange: (String) -> Unit,
    locale: Locale,
    onCancel: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val parsed = input.toIntOrNull()
    val error = dayStepsError(input = input, parsed = parsed, locale = locale)
    Text(
        text = stringResource(R.string.report_day_edit_title),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(Spacing.xs))
    OutlinedTextField(
        value = input,
        onValueChange = { value -> onInputChange(value.filter(Char::isDigit).take(MAX_STEP_INPUT_DIGITS)) },
        label = { Text(stringResource(R.string.report_day_edit_input_label)) },
        singleLine = true,
        isError = error != null,
        supportingText =
            error?.let { message ->
                {
                    Text(
                        text = message,
                        modifier = Modifier.testTag("report_day_edit_error"),
                    )
                }
            },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().testTag("report_day_edit_input"),
    )
    Spacer(Modifier.height(Spacing.sm))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        TextButton(onClick = onCancel, modifier = Modifier.testTag("report_day_edit_cancel")) {
            Text(stringResource(DesignR.string.action_cancel))
        }
        Spacer(Modifier.width(Spacing.sm))
        Button(
            onClick = {
                val steps = parsed?.takeIf { it in 0..StepDay.MAX_STEPS_PER_DAY }
                if (steps != null) onConfirm(steps)
            },
            enabled = error == null,
            modifier = Modifier.testTag("report_day_edit_save"),
        ) {
            Text(stringResource(DesignR.string.action_save))
        }
    }
}

private const val MAX_STEP_INPUT_DIGITS = 7
