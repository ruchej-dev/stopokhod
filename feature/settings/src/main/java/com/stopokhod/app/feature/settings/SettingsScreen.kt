package com.stopokhod.app.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.core.data.diagnostics.CrashComponent
import com.stopokhod.app.core.designsystem.components.CollapsibleSectionCard
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.components.SectionDescription
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatDate
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.designsystem.formatTimestamp
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.AppLanguage
import com.stopokhod.app.core.model.MapProvider
import com.stopokhod.app.core.model.RouteDetail
import com.stopokhod.app.core.model.StepDay
import java.util.Locale

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onOpenHealthConnect: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val exportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(CSV_MIME_TYPE)) { uri ->
            if (uri != null) viewModel.exportCsv(uri.toString())
        }
    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) viewModel.importCsv(uri.toString())
        }
    SettingsScreen(
        state = state,
        onBack = onBack,
        onAppIconSelect = viewModel::setAppIcon,
        onLanguageSelect = viewModel::setAppLanguage,
        onSetTodaySteps = viewModel::setTodaySteps,
        onCrashReportsOptOutChange = viewModel::setCrashReportsOptOut,
        onAnalyticsOptInChange = viewModel::setAnalyticsOptIn,
        onClearCrashReport = viewModel::clearCrashReport,
        onExportCsv = { exportLauncher.launch(viewModel.suggestedExportFileName()) },
        onDeleteAllData = viewModel::deleteAllData,
        onImportCsv = { importLauncher.launch(IMPORT_MIME_TYPES) },
        onConfirmImport = viewModel::confirmImport,
        onCancelImport = viewModel::cancelImport,
        onOpenHealthConnect = onOpenHealthConnect,
        onMapProviderSelect = viewModel::setMapProvider,
        onRouteDetailSelect = viewModel::setRouteDetail,
        onCartoApiKeyChange = viewModel::setCartoApiKey,
        onGoogleApiKeyChange = viewModel::setGoogleApiKey,
    )
}

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onAppIconSelect: (AppIcon) -> Unit,
    onSetTodaySteps: (Int) -> Unit,
    onLanguageSelect: (AppLanguage) -> Unit = {},
    onCrashReportsOptOutChange: (Boolean) -> Unit = {},
    onAnalyticsOptInChange: (Boolean) -> Unit = {},
    onClearCrashReport: () -> Unit = {},
    onExportCsv: () -> Unit = {},
    onDeleteAllData: () -> Unit = {},
    onImportCsv: () -> Unit = {},
    onConfirmImport: () -> Unit = {},
    onCancelImport: () -> Unit = {},
    onOpenHealthConnect: () -> Unit = {},
    onMapProviderSelect: (MapProvider) -> Unit = {},
    onRouteDetailSelect: (RouteDetail) -> Unit = {},
    onCartoApiKeyChange: (String) -> Unit = {},
    onGoogleApiKeyChange: (String) -> Unit = {},
) {
    val locale = currentLocale()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val pendingImport = state.pendingImport

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .testTag("settings_screen")
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
    ) {
        ScreenHeader(title = stringResource(R.string.settings_title), onBack = onBack)

        if (state.saveFailed) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.settings_save_error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Spacer(Modifier.height(8.dp))

        LanguageSection(state = state, onLanguageSelect = onLanguageSelect)

        Spacer(Modifier.height(16.dp))

        MapSettingsSection(
            state = state,
            onMapProviderSelect = onMapProviderSelect,
            onRouteDetailSelect = onRouteDetailSelect,
            onCartoApiKeyChange = onCartoApiKeyChange,
            onGoogleApiKeyChange = onGoogleApiKeyChange,
        )

        Spacer(Modifier.height(16.dp))

        SectionCard(title = stringResource(R.string.settings_section_icon)) {
            SectionDescription(
                text = stringResource(R.string.settings_icon_desc),
                modifier = Modifier.testTag("settings_icon_desc"),
            )
            Spacer(Modifier.height(12.dp))
            AppIcon.entries.chunked(2).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { icon ->
                        IconOption(
                            icon = icon,
                            selected = state.appIcon == icon,
                            onSelect = { onAppIconSelect(icon) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            if (state.iconChangeFailed) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.settings_icon_error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        HealthConnectSection(onOpenHealthConnect = onOpenHealthConnect)

        Spacer(Modifier.height(16.dp))

        TodayStepsSection(
            todaySteps = state.todaySteps,
            locale = locale,
            onConfirm = onSetTodaySteps,
        )

        Spacer(Modifier.height(16.dp))

        DataSection(
            state = state,
            onExportCsv = onExportCsv,
            onDeleteAllData = { confirmDelete = true },
            onImportCsv = onImportCsv,
        )

        Spacer(Modifier.height(16.dp))

        DiagnosticsSection(
            state = state,
            locale = locale,
            onCrashReportsOptOutChange = onCrashReportsOptOutChange,
            onAnalyticsOptInChange = onAnalyticsOptInChange,
            onClearCrashReport = onClearCrashReport,
        )
    }

    if (pendingImport != null) {
        AlertDialog(
            onDismissRequest = onCancelImport,
            title = { Text(stringResource(R.string.settings_import_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.settings_import_confirm_body,
                        pendingImport.days,
                        formatDate(pendingImport.firstDate, locale),
                        formatDate(pendingImport.lastDate, locale),
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmImport,
                    modifier = Modifier.testTag("settings_import_confirm"),
                ) { Text(stringResource(R.string.settings_import_confirm_action)) }
            },
            dismissButton = {
                TextButton(
                    onClick = onCancelImport,
                    modifier = Modifier.testTag("settings_import_cancel"),
                ) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.settings_delete_confirm_title)) },
            text = { Text(stringResource(R.string.settings_delete_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDeleteAllData()
                    },
                    modifier = Modifier.testTag("settings_delete_confirm"),
                ) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmDelete = false },
                    modifier = Modifier.testTag("settings_delete_cancel"),
                ) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun LanguageSection(
    state: SettingsUiState,
    onLanguageSelect: (AppLanguage) -> Unit,
) {
    SectionCard(
        title = stringResource(R.string.settings_section_language),
        modifier = Modifier.testTag("settings_language"),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppLanguage.entries.forEach { language ->
                FilterChip(
                    selected = state.appLanguage == language,
                    onClick = { onLanguageSelect(language) },
                    label = { Text(stringResource(language.titleRes())) },
                    modifier = Modifier.testTag("settings_language_${language.name}"),
                )
            }
        }
        if (state.languageChangeFailed) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.settings_language_error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("settings_language_error"),
            )
        }
    }
}

@Composable
private fun TodayStepsSection(
    todaySteps: Int,
    locale: Locale,
    onConfirm: (Int) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var input by rememberSaveable { mutableStateOf("") }

    SectionCard(
        title = stringResource(R.string.settings_section_today_steps),
        modifier = Modifier.testTag("settings_today_steps"),
    ) {
        SectionDescription(
            text = stringResource(R.string.settings_today_steps_desc),
            modifier = Modifier.testTag("settings_today_steps_desc"),
        )
        Spacer(Modifier.height(12.dp))
        if (editing) {
            TodayStepsEditor(
                input = input,
                onInputChange = { input = it },
                locale = locale,
                onCancel = { editing = false },
                onConfirm = { steps ->
                    editing = false
                    onConfirm(steps)
                },
            )
        } else {
            TodayStepsSummary(
                todaySteps = todaySteps,
                locale = locale,
                onEdit = {
                    input = todaySteps.toString()
                    editing = true
                },
            )
        }
    }
}

@Composable
private fun TodayStepsSummary(
    todaySteps: Int,
    locale: Locale,
    onEdit: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.settings_today_steps_current),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = formatInt(todaySteps, locale),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.testTag("settings_today_steps_value"),
            )
        }
        Spacer(Modifier.width(12.dp))
        OutlinedButton(
            onClick = onEdit,
            modifier = Modifier.heightIn(min = 48.dp).testTag("settings_edit_today"),
        ) {
            Text(stringResource(R.string.action_edit))
        }
    }
}

@Composable
private fun TodayStepsEditor(
    input: String,
    onInputChange: (String) -> Unit,
    locale: Locale,
    onCancel: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val parsed = input.toIntOrNull()
    val error =
        when {
            input.isEmpty() -> {
                stringResource(R.string.settings_today_steps_error_empty)
            }

            parsed == null || parsed > StepDay.MAX_STEPS_PER_DAY -> {
                stringResource(
                    R.string.settings_today_steps_error_range,
                    formatInt(StepDay.MAX_STEPS_PER_DAY, locale),
                )
            }

            else -> {
                null
            }
        }

    OutlinedTextField(
        value = input,
        onValueChange = { value -> onInputChange(value.filter(Char::isDigit).take(MAX_STEP_INPUT_DIGITS)) },
        label = { Text(stringResource(R.string.settings_today_steps_input_label)) },
        singleLine = true,
        isError = error != null,
        supportingText =
            error?.let { message ->
                {
                    Text(
                        text = message,
                        modifier = Modifier.testTag("settings_today_steps_error"),
                    )
                }
            },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().testTag("settings_today_steps_input"),
    )
    Spacer(Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        TextButton(
            onClick = onCancel,
            modifier = Modifier.heightIn(min = 48.dp).testTag("settings_today_steps_cancel"),
        ) {
            Text(stringResource(R.string.action_cancel))
        }
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = {
                val steps = parsed?.takeIf { it in 0..StepDay.MAX_STEPS_PER_DAY }
                if (steps != null) onConfirm(steps)
            },
            enabled = error == null,
            modifier = Modifier.heightIn(min = 48.dp).testTag("settings_today_steps_save"),
        ) {
            Text(stringResource(R.string.action_save))
        }
    }
}

@Composable
private fun DataSection(
    state: SettingsUiState,
    onExportCsv: () -> Unit,
    onDeleteAllData: () -> Unit,
    onImportCsv: () -> Unit,
) {
    SectionCard(
        title = stringResource(R.string.settings_section_data),
        modifier = Modifier.testTag("settings_data"),
    ) {
        SectionDescription(
            text = stringResource(R.string.settings_data_desc),
            modifier = Modifier.testTag("settings_data_desc"),
        )
        Spacer(Modifier.height(12.dp))
        DataActionsRow(
            onExportCsv = onExportCsv,
            onImportCsv = onImportCsv,
            onDeleteAllData = onDeleteAllData,
        )
        DataActionMessages(action = state.dataAction)
    }
}

@Composable
private fun DataActionsRow(
    onExportCsv: () -> Unit,
    onImportCsv: () -> Unit,
    onDeleteAllData: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilledTonalIconButton(
            onClick = onExportCsv,
            modifier = Modifier.testTag("settings_export_csv"),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_export_csv),
                contentDescription = stringResource(R.string.action_export_csv),
            )
        }
        FilledTonalIconButton(
            onClick = onImportCsv,
            modifier = Modifier.testTag("settings_import_csv"),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_import_csv),
                contentDescription = stringResource(R.string.action_import_csv),
            )
        }
        FilledTonalIconButton(
            onClick = onDeleteAllData,
            modifier = Modifier.testTag("settings_delete_all"),
        ) {
            Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = stringResource(R.string.action_delete_all_data),
                tint = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun DataActionMessages(action: DataActionState) {
    action.exportedDays?.let { days ->
        DataActionMessage(
            text = stringResource(R.string.settings_export_success, days),
            color = MaterialTheme.colorScheme.secondary,
            testTag = "settings_export_success",
        )
    }
    if (action.exportFailed) {
        DataActionMessage(
            text = stringResource(R.string.settings_export_error),
            color = MaterialTheme.colorScheme.error,
            testTag = "settings_export_error",
        )
    }
    action.importedDays?.let { days ->
        DataActionMessage(
            text = stringResource(R.string.settings_import_success, days),
            color = MaterialTheme.colorScheme.secondary,
            testTag = "settings_import_success",
        )
    }
    if (action.importFailed) {
        DataActionMessage(
            text = stringResource(R.string.settings_import_error),
            color = MaterialTheme.colorScheme.error,
            testTag = "settings_import_error",
        )
    }
    if (action.dataDeleted) {
        DataActionMessage(
            text = stringResource(R.string.settings_delete_success),
            color = MaterialTheme.colorScheme.secondary,
            testTag = "settings_delete_success",
        )
    }
    if (action.deleteFailed) {
        DataActionMessage(
            text = stringResource(R.string.settings_delete_error),
            color = MaterialTheme.colorScheme.error,
            testTag = "settings_delete_error",
        )
    }
}

@Composable
private fun HealthConnectSection(onOpenHealthConnect: () -> Unit) {
    SectionCard(
        title = stringResource(R.string.settings_section_health_connect),
        modifier = Modifier.testTag("settings_health_connect_section"),
    ) {
        SectionDescription(
            text = stringResource(R.string.settings_health_connect_desc),
            modifier = Modifier.testTag("settings_health_connect_desc"),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onOpenHealthConnect,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_health_connect"),
        ) {
            Text(stringResource(R.string.action_open_health_connect))
        }
    }
}

@Composable
private fun DataActionMessage(
    text: String,
    color: Color,
    testTag: String,
) {
    Spacer(Modifier.height(6.dp))
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = color,
        modifier = Modifier.testTag(testTag),
    )
}

@Composable
private fun IconOption(
    icon: AppIcon,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val idle = MaterialTheme.colorScheme.surfaceVariant
    val title = stringResource(icon.titleRes())

    Column(
        modifier =
            modifier
                .clip(MaterialTheme.shapes.medium)
                .clickable(onClick = onSelect)
                .heightIn(min = 48.dp)
                .padding(vertical = 10.dp)
                .testTag("settings_icon_${icon.name}"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .size(74.dp)
                    .clip(CircleShape)
                    .border(if (selected) 3.dp else 1.dp, if (selected) accent else idle, CircleShape)
                    .padding(4.dp),
        ) {
            Image(
                painter = painterResource(icon.previewRes()),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DiagnosticsSection(
    state: SettingsUiState,
    locale: java.util.Locale,
    onCrashReportsOptOutChange: (Boolean) -> Unit,
    onAnalyticsOptInChange: (Boolean) -> Unit,
    onClearCrashReport: () -> Unit,
) {
    CollapsibleSectionCard(
        title = stringResource(R.string.settings_section_diagnostics),
        testTag = "settings_diagnostics",
    ) {
        SectionDescription(
            text = stringResource(R.string.settings_privacy_summary),
            modifier = Modifier.testTag("settings_privacy_summary"),
        )
        Spacer(Modifier.height(8.dp))
        ToggleRow(
            title = stringResource(R.string.settings_crash_reports_title),
            description = stringResource(R.string.settings_crash_reports_desc),
            checked = !state.crashReportsOptOut,
            onCheckedChange = { checked -> onCrashReportsOptOutChange(!checked) },
            testTag = "settings_crash_reports",
        )
        ToggleRow(
            title = stringResource(R.string.settings_analytics_title),
            description = stringResource(R.string.settings_analytics_desc),
            checked = state.analyticsOptIn,
            onCheckedChange = onAnalyticsOptInChange,
            testTag = "settings_analytics",
        )
        state.lastCrash?.let { report ->
            CrashReportBlock(report = report, locale = locale, onClearCrashReport = onClearCrashReport)
        }
    }
}

@Composable
private fun CrashReportBlock(
    report: com.stopokhod.app.core.data.diagnostics.CrashReport,
    locale: java.util.Locale,
    onClearCrashReport: () -> Unit,
) {
    Spacer(Modifier.height(12.dp))
    val component =
        stringResource(
            if (report.component == CrashComponent.SERVICE) {
                R.string.settings_crash_component_service
            } else {
                R.string.settings_crash_component_app
            },
        )
    Text(
        text = stringResource(R.string.settings_last_crash_title),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.testTag("settings_crash_title"),
    )
    Spacer(Modifier.height(4.dp))
    Text(
        text =
            stringResource(
                R.string.settings_crash_summary,
                formatTimestamp(report.occurredAt, locale),
                component,
                report.exceptionType,
            ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(8.dp))
    SelectionContainer {
        Text(
            text = report.format(),
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            maxLines = MAX_CRASH_REPORT_LINES,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("settings_crash_report"),
        )
    }
    Spacer(Modifier.height(8.dp))
    OutlinedButton(
        onClick = onClearCrashReport,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_crash_clear"),
    ) {
        Text(stringResource(R.string.settings_crash_clear))
    }
}

@Composable
private fun ToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(vertical = 6.dp)
                .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag("${testTag}_toggle"),
        )
    }
}

private const val MAX_CRASH_REPORT_LINES = 12
private val IMPORT_MIME_TYPES = arrayOf("text/*", "application/csv", "application/vnd.ms-excel")

private const val CSV_MIME_TYPE = "text/csv"
private val MAX_STEP_INPUT_DIGITS = StepDay.MAX_STEPS_PER_DAY.toString().length
