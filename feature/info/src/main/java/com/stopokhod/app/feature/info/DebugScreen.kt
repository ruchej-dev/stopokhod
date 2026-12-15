package com.stopokhod.app.feature.info

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.core.designsystem.components.InfoRow
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatDecimal
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.designsystem.formatShortDateTime
import com.stopokhod.app.core.designsystem.formatTimeOfDay
import com.stopokhod.app.core.model.StepDebugEvent
import com.stopokhod.app.core.model.StepDebugEventKind
import com.stopokhod.app.core.model.TrackingState
import java.util.Locale
import com.stopokhod.app.core.designsystem.R as DesignR

@Composable
fun DebugRoute(
    onBack: () -> Unit,
    viewModel: DebugViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val exportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(DEBUG_CSV_MIME_TYPE)) { uri ->
            if (uri != null) viewModel.exportCsv(uri.toString())
        }
    DebugScreen(
        state = state,
        onBack = onBack,
        onEnabledChange = viewModel::setEnabled,
        onExportCsv = { exportLauncher.launch(viewModel.suggestedExportFileName()) },
        onClearReport = viewModel::clearReport,
    )
}

@Composable
fun DebugScreen(
    state: DebugUiState,
    onBack: () -> Unit,
    onEnabledChange: (Boolean) -> Unit = {},
    onExportCsv: () -> Unit = {},
    onClearReport: () -> Unit = {},
) {
    val locale = currentLocale()
    var confirmClear by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .testTag("debug_screen")
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
    ) {
        ScreenHeader(title = stringResource(R.string.debug_title), onBack = onBack)
        Spacer(Modifier.height(8.dp))
        DebugToggleCard(
            state = state,
            onEnabledChange = onEnabledChange,
        )
        Spacer(Modifier.height(16.dp))
        DebugReportCard(
            state = state,
            locale = locale,
            onExportCsv = onExportCsv,
            onClearReport = { confirmClear = true },
        )
        Spacer(Modifier.height(16.dp))
        DebugEventsCard(events = state.events, locale = locale)
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.debug_clear_confirm_title)) },
            text = { Text(stringResource(R.string.debug_clear_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        onClearReport()
                    },
                    modifier = Modifier.testTag("debug_clear_confirm"),
                ) { Text(stringResource(R.string.debug_clear_confirm_action)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmClear = false },
                    modifier = Modifier.testTag("debug_clear_cancel"),
                ) { Text(stringResource(R.string.debug_cancel)) }
            },
        )
    }
}

@Composable
private fun DebugToggleCard(
    state: DebugUiState,
    onEnabledChange: (Boolean) -> Unit,
) {
    SectionCard(
        title = stringResource(R.string.debug_section_mode),
        modifier = Modifier.testTag("debug_mode_card"),
    ) {
        Text(
            text = stringResource(R.string.debug_mode_description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text =
                    stringResource(
                        if (state.enabled) R.string.debug_status_on else R.string.debug_status_off,
                    ),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = state.enabled,
                onCheckedChange = onEnabledChange,
                enabled = state.loaded && !state.action.busy,
                modifier = Modifier.testTag("debug_toggle"),
            )
        }
        if (state.enabled && state.tracking !is TrackingState.Running) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.debug_tracking_required),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("debug_tracking_hint"),
            )
        }
        if (state.action.saveFailed) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.debug_save_error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("debug_save_error"),
            )
        }
    }
}

@Composable
private fun DebugReportCard(
    state: DebugUiState,
    locale: Locale,
    onExportCsv: () -> Unit,
    onClearReport: () -> Unit,
) {
    val none = stringResource(DesignR.string.value_none)
    val quietThreshold = formatDecimal(StepDebugEvent.QUIET_MOTION_DEVIATION, locale, 1)
    SectionCard(
        title = stringResource(R.string.debug_section_report),
        modifier = Modifier.testTag("debug_summary"),
    ) {
        InfoRow(
            title = stringResource(R.string.debug_summary_started),
            value = state.startedAtMs?.let { formatShortDateTime(it, locale) } ?: none,
        )
        InfoRow(
            title = stringResource(R.string.debug_summary_last_event),
            value = state.lastEventAtMs?.let { formatShortDateTime(it, locale) } ?: none,
        )
        InfoRow(
            title = stringResource(R.string.debug_summary_events),
            value = formatInt(state.eventsCount, locale),
        )
        InfoRow(
            title = stringResource(R.string.debug_summary_steps_added),
            value = formatInt(state.stepsAdded, locale),
        )
        InfoRow(
            title = stringResource(R.string.debug_summary_stationary_steps, quietThreshold),
            value = formatInt(state.stationarySteps, locale),
            valueColor = MaterialTheme.colorScheme.primary,
        )
        InfoRow(
            title = stringResource(R.string.debug_summary_motion_samples),
            value = formatInt(state.motionEvents, locale),
        )
        InfoRow(
            title = stringResource(R.string.debug_summary_raw_counter),
            value =
                if (state.rawStart != null && state.rawLast != null) {
                    "${formatInt(state.rawStart.toInt(), locale)} → ${formatInt(state.rawLast.toInt(), locale)}"
                } else {
                    none
                },
        )
        InfoRow(
            title = stringResource(R.string.debug_summary_today_steps),
            value = formatInt(state.todaySteps, locale),
        )
        DebugReportActions(
            state = state,
            onExportCsv = onExportCsv,
            onClearReport = onClearReport,
        )
    }
}

@Composable
private fun DebugReportActions(
    state: DebugUiState,
    onExportCsv: () -> Unit,
    onClearReport: () -> Unit,
) {
    DebugActionMessages(state.action)
    Spacer(Modifier.height(8.dp))
    OutlinedButton(
        onClick = onExportCsv,
        enabled = !state.action.busy && state.eventsCount > 0,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("debug_export"),
    ) {
        Text(stringResource(R.string.debug_export_csv))
    }
    Spacer(Modifier.height(8.dp))
    OutlinedButton(
        onClick = onClearReport,
        enabled = !state.action.busy && (state.eventsCount > 0 || state.enabled),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("debug_clear"),
    ) {
        Text(stringResource(R.string.debug_clear))
    }
}

@Composable
private fun DebugActionMessages(action: DebugActionState) {
    val success = MaterialTheme.colorScheme.secondary
    val error = MaterialTheme.colorScheme.error
    action.exportedEvents?.let { count ->
        DebugMessage(
            text = stringResource(R.string.debug_export_success, count),
            color = success,
            testTag = "debug_export_success",
        )
    }
    if (action.exportFailed) {
        DebugMessage(
            text = stringResource(R.string.debug_export_error),
            color = error,
            testTag = "debug_export_error",
        )
    }
    if (action.clearFailed) {
        DebugMessage(
            text = stringResource(R.string.debug_clear_error),
            color = error,
            testTag = "debug_clear_error",
        )
    }
}

@Composable
private fun DebugMessage(
    text: String,
    color: Color,
    testTag: String,
) {
    Spacer(Modifier.height(4.dp))
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = color,
        modifier = Modifier.testTag(testTag),
    )
}

@Composable
private fun DebugEventsCard(
    events: List<StepDebugEvent>,
    locale: Locale,
) {
    SectionCard(
        title = stringResource(R.string.debug_section_events),
        modifier = Modifier.testTag("debug_events"),
    ) {
        if (events.isEmpty()) {
            Text(
                text = stringResource(R.string.debug_events_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("debug_events_empty"),
            )
        } else {
            events.forEach { event -> DebugEventRow(event = event, locale = locale) }
        }
    }
}

@Composable
private fun DebugEventRow(
    event: StepDebugEvent,
    locale: Locale,
) {
    val motion =
        event.motion?.let { value ->
            stringResource(R.string.debug_motion_value, formatDecimal(value, locale, 2))
        } ?: stringResource(DesignR.string.value_none)
    val kindLabel =
        stringResource(
            when (event.kind) {
                StepDebugEventKind.RAW_COUNTER -> R.string.debug_kind_raw
                StepDebugEventKind.STEP_DELTA -> R.string.debug_kind_delta
                StepDebugEventKind.MOTION -> R.string.debug_kind_motion
            },
        )
    val details =
        when (event.kind) {
            StepDebugEventKind.RAW_COUNTER -> {
                stringResource(
                    R.string.debug_event_raw,
                    formatInt(event.raw?.toInt() ?: 0, locale),
                    formatInt(event.delta, locale),
                    formatInt(event.todaySteps, locale),
                    motion,
                )
            }

            StepDebugEventKind.STEP_DELTA -> {
                stringResource(
                    R.string.debug_event_delta,
                    formatInt(event.delta, locale),
                    formatInt(event.todaySteps, locale),
                    motion,
                )
            }

            StepDebugEventKind.MOTION -> {
                stringResource(R.string.debug_event_motion, motion)
            }
        }
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            text = "${formatTimeOfDay(event.timestampMs, locale)} · $kindLabel",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = details,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val DEBUG_CSV_MIME_TYPE = "text/csv"
