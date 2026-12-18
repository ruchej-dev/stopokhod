package com.stopokhod.app.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.stopokhod.app.core.data.DataSelection
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.components.SectionDescription
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatLongDate
import com.stopokhod.app.core.designsystem.theme.Dimensions
import com.stopokhod.app.core.designsystem.theme.Spacing
import com.stopokhod.app.core.model.DateRange
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private enum class DateTarget { FROM, TO }

/** Export form: all history or a date range, with checkboxes for each data section. */
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("LongMethod", "CyclomaticComplexMethod", "ComplexCondition")
@Composable
fun ExportDataDialog(
    onDismiss: () -> Unit,
    onConfirm: (DataSelection) -> Unit,
) {
    var allTime by rememberSaveable { mutableStateOf(true) }
    var fromIso by rememberSaveable { mutableStateOf("") }
    var toIso by rememberSaveable { mutableStateOf("") }
    var includeSettings by rememberSaveable { mutableStateOf(true) }
    var includeSteps by rememberSaveable { mutableStateOf(true) }
    var includeWorkouts by rememberSaveable { mutableStateOf(true) }
    var includeRoutes by rememberSaveable { mutableStateOf(true) }
    var dateTarget by rememberSaveable { mutableStateOf<DateTarget?>(null) }
    val locale = currentLocale()
    val from = fromIso.takeIf { it.isNotBlank() }?.let(LocalDate::parse)
    val to = toIso.takeIf { it.isNotBlank() }?.let(LocalDate::parse)
    val rangeInvalid =
        !allTime && (from == null || to == null || from.isAfter(to))
    val anyData = includeSettings || includeSteps || includeWorkouts

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize().testTag("export_data_dialog"),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = Dimensions.screenHorizontal)
                        .padding(top = Spacing.sm, bottom = Spacing.xxl),
            ) {
                ScreenHeader(
                    title = stringResource(R.string.export_data_title),
                    onBack = onDismiss,
                )
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    SectionCard(title = stringResource(R.string.export_period_title)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            FilterChip(
                                selected = allTime,
                                onClick = { allTime = true },
                                label = { Text(stringResource(R.string.export_period_all)) },
                                modifier = Modifier.testTag("export_period_all"),
                            )
                            FilterChip(
                                selected = !allTime,
                                onClick = { allTime = false },
                                label = { Text(stringResource(R.string.export_period_range)) },
                                modifier = Modifier.testTag("export_period_range"),
                            )
                        }
                        if (!allTime) {
                            Spacer(Modifier.height(Spacing.sm))
                            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                OutlinedButton(
                                    onClick = { dateTarget = DateTarget.FROM },
                                    modifier = Modifier.weight(1f).testTag("export_date_from"),
                                ) {
                                    Text(
                                        text =
                                            stringResource(
                                                R.string.export_date_from_value,
                                                from?.let { formatLongDate(it, locale) }
                                                    ?: stringResource(R.string.export_date_pick),
                                            ),
                                    )
                                }
                                OutlinedButton(
                                    onClick = { dateTarget = DateTarget.TO },
                                    modifier = Modifier.weight(1f).testTag("export_date_to"),
                                ) {
                                    Text(
                                        text =
                                            stringResource(
                                                R.string.export_date_to_value,
                                                to?.let { formatLongDate(it, locale) }
                                                    ?: stringResource(R.string.export_date_pick),
                                            ),
                                    )
                                }
                            }
                            if (rangeInvalid && from != null && to != null && from.isAfter(to)) {
                                Text(
                                    text = stringResource(R.string.export_range_error),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.testTag("export_range_error"),
                                )
                            }
                        }
                    }
                    SectionCard(title = stringResource(R.string.export_data_types_title)) {
                        ExportCheckRow(
                            title = stringResource(R.string.export_type_settings),
                            checked = includeSettings,
                            onCheckedChange = { includeSettings = it },
                            tag = "export_option_settings",
                        )
                        ExportCheckRow(
                            title = stringResource(R.string.export_type_steps),
                            checked = includeSteps,
                            onCheckedChange = { includeSteps = it },
                            tag = "export_option_steps",
                        )
                        ExportCheckRow(
                            title = stringResource(R.string.export_type_workouts),
                            checked = includeWorkouts,
                            onCheckedChange = { includeWorkouts = it },
                            tag = "export_option_workouts",
                        )
                        ExportCheckRow(
                            title = stringResource(R.string.export_type_routes),
                            checked = includeRoutes,
                            onCheckedChange = { includeRoutes = it },
                            tag = "export_option_routes",
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        SectionDescription(
                            text = stringResource(R.string.export_format_note),
                            modifier = Modifier.testTag("export_format_note"),
                        )
                    }
                    Button(
                        onClick = {
                            onConfirm(
                                DataSelection(
                                    includeSteps = includeSteps,
                                    includeSettings = includeSettings,
                                    includeWorkouts = includeWorkouts,
                                    includeRoutes = includeRoutes,
                                    dateRange = if (allTime) null else DateRange(from!!, to!!),
                                ),
                            )
                        },
                        enabled = anyData && (allTime || (from != null && to != null && !from.isAfter(to))),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = Dimensions.touchTarget)
                                .testTag("export_confirm"),
                    ) {
                        Text(stringResource(R.string.export_confirm))
                    }
                }
            }
        }
    }

    val target = dateTarget
    if (target != null) {
        val initial = if (target == DateTarget.FROM) from else to
        val pickerState =
            rememberDatePickerState(
                initialSelectedDateMillis =
                    initial?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
            )
        DatePickerDialog(
            onDismissRequest = { dateTarget = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        val picked =
                            pickerState.selectedDateMillis?.let {
                                Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                            }
                        if (picked != null) {
                            if (target == DateTarget.FROM) fromIso = picked.toString() else toIso = picked.toString()
                        }
                        dateTarget = null
                    },
                    modifier = Modifier.testTag("export_date_confirm"),
                ) {
                    Text(stringResource(R.string.export_date_apply))
                }
            },
            dismissButton = {
                TextButton(onClick = { dateTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun ExportCheckRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange)
                .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Spacer(Modifier.padding(start = Spacing.sm))
        Text(text = title, style = MaterialTheme.typography.bodyMedium)
    }
}
