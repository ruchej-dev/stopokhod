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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.core.data.diagnostics.CrashComponent
import com.stopokhod.app.core.data.settings.SettingsSpec
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatDecimal
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.designsystem.formatTimestamp
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.AppLanguage

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val exportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(CSV_MIME_TYPE)) { uri ->
            if (uri != null) viewModel.exportCsv(uri.toString())
        }
    SettingsScreen(
        state = state,
        onBack = onBack,
        onGoalChange = viewModel::setGoal,
        onStepLengthChange = viewModel::setStepLength,
        onWeightChange = viewModel::setWeight,
        onSensitivityChange = viewModel::setSensitivity,
        onAppIconSelect = viewModel::setAppIcon,
        onLanguageSelect = viewModel::setAppLanguage,
        onResetToday = viewModel::resetToday,
        onCrashReportsOptOutChange = viewModel::setCrashReportsOptOut,
        onAnalyticsOptInChange = viewModel::setAnalyticsOptIn,
        onClearCrashReport = viewModel::clearCrashReport,
        onExportCsv = { exportLauncher.launch(viewModel.suggestedExportFileName()) },
        onDeleteAllData = viewModel::deleteAllData,
        onCheckUpdates = viewModel::checkForUpdates,
    )
}

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onGoalChange: (Int) -> Unit,
    onStepLengthChange: (Float) -> Unit,
    onWeightChange: (Float) -> Unit,
    onSensitivityChange: (Int) -> Unit,
    onAppIconSelect: (AppIcon) -> Unit,
    onResetToday: () -> Unit,
    onLanguageSelect: (AppLanguage) -> Unit = {},
    onCrashReportsOptOutChange: (Boolean) -> Unit = {},
    onAnalyticsOptInChange: (Boolean) -> Unit = {},
    onClearCrashReport: () -> Unit = {},
    onExportCsv: () -> Unit = {},
    onDeleteAllData: () -> Unit = {},
    onCheckUpdates: () -> Unit = {},
) {
    val locale = currentLocale()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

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

        SectionCard(title = stringResource(R.string.settings_section_goal)) {
            SettingSlider(
                title = stringResource(R.string.settings_goal_title),
                value = state.goal.steps.toFloat(),
                spec = SettingsSpec.goal,
                format = { formatInt(it.toInt(), locale) },
                onValueChange = { onGoalChange(it.toInt()) },
                description = stringResource(R.string.settings_goal_desc),
                testTag = "settings_goal",
            )

            Spacer(Modifier.height(8.dp))

            SettingSlider(
                title = stringResource(R.string.settings_step_length_title),
                value = state.stepLength.centimeters,
                spec = SettingsSpec.stepLength,
                format = { formatDecimal(it, locale, decimals = SettingsSpec.stepLength.decimals) },
                onValueChange = onStepLengthChange,
                description = stringResource(R.string.settings_step_length_desc),
                testTag = "settings_step_length",
            )

            Spacer(Modifier.height(8.dp))

            SettingSlider(
                title = stringResource(R.string.settings_weight_title),
                value = state.weight.kilograms,
                spec = SettingsSpec.weight,
                format = { formatDecimal(it, locale, decimals = SettingsSpec.weight.decimals) },
                onValueChange = onWeightChange,
                description = stringResource(R.string.settings_weight_desc),
                testTag = "settings_weight",
            )
        }

        Spacer(Modifier.height(16.dp))

        SectionCard(title = stringResource(R.string.settings_section_sensitivity)) {
            SettingSlider(
                title = stringResource(R.string.settings_sensitivity_level),
                value = state.sensitivity.value.toFloat(),
                spec = SettingsSpec.sensitivity,
                format = { formatInt(it.toInt(), locale) },
                onValueChange = { onSensitivityChange(it.toInt()) },
                description = null,
                testTag = "settings_sensitivity",
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(state.sensitivity.band().descriptionRes()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.settings_sensitivity_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(16.dp))

        SectionCard(title = stringResource(R.string.settings_section_icon)) {
            Text(
                text = stringResource(R.string.settings_icon_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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

        DataSection(
            state = state,
            onExportCsv = onExportCsv,
            onDeleteAllData = { confirmDelete = true },
        )

        Spacer(Modifier.height(16.dp))

        DiagnosticsSection(
            state = state,
            locale = locale,
            onCrashReportsOptOutChange = onCrashReportsOptOutChange,
            onAnalyticsOptInChange = onAnalyticsOptInChange,
            onClearCrashReport = onClearCrashReport,
        )

        Spacer(Modifier.height(16.dp))

        AboutSection(state = state.about, onCheckUpdates = onCheckUpdates)

        Spacer(Modifier.height(16.dp))

        OutlinedButton(
            onClick = onResetToday,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_reset_today"),
        ) {
            Text(stringResource(R.string.action_reset_today))
        }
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
        Text(
            text = stringResource(R.string.settings_language_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        AppLanguage.entries.forEach { language ->
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { onLanguageSelect(language) }
                        .testTag("settings_language_${language.name}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = state.appLanguage == language,
                    onClick = null,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(language.titleRes()),
                    style = MaterialTheme.typography.bodyMedium,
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
private fun AboutSection(
    state: AboutUiState,
    onCheckUpdates: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val checking = state.updateStatus == UpdateStatus.CHECKING
    SectionCard(
        title = stringResource(R.string.settings_section_about),
        modifier = Modifier.testTag("settings_about"),
    ) {
        Text(
            text =
                stringResource(
                    R.string.settings_about_version,
                    state.version.ifBlank { stringResource(com.stopokhod.app.core.designsystem.R.string.value_none) },
                ),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag("settings_about_version"),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.settings_about_update_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onCheckUpdates,
            enabled = !checking,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_check_updates"),
        ) {
            Text(
                stringResource(
                    if (checking) R.string.action_checking_updates else R.string.action_check_updates,
                ),
            )
        }
        AboutUpdateResult(
            state = state,
            onOpenRelease = { url -> uriHandler.openUri(url) },
        )
    }
}

@Composable
private fun AboutUpdateResult(
    state: AboutUiState,
    onOpenRelease: (String) -> Unit,
) {
    val secondary = MaterialTheme.colorScheme.secondary
    when (state.updateStatus) {
        UpdateStatus.UP_TO_DATE -> {
            AboutMessage(
                text = stringResource(R.string.settings_update_up_to_date),
                color = secondary,
                testTag = "settings_update_up_to_date",
            )
        }

        UpdateStatus.UPDATE_AVAILABLE -> {
            AboutMessage(
                text = stringResource(R.string.settings_update_available, state.latestVersion.orEmpty()),
                color = secondary,
                testTag = "settings_update_available",
            )
            val url = state.releaseUrl
            if (!url.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onOpenRelease(url) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_open_release"),
                ) {
                    Text(stringResource(R.string.action_open_release))
                }
            }
        }

        UpdateStatus.FAILED -> {
            AboutMessage(
                text = stringResource(R.string.settings_update_check_error),
                color = MaterialTheme.colorScheme.error,
                testTag = "settings_update_check_error",
            )
        }

        UpdateStatus.IDLE, UpdateStatus.CHECKING -> {
            Unit
        }
    }
}

@Composable
private fun AboutMessage(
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
private fun DataSection(
    state: SettingsUiState,
    onExportCsv: () -> Unit,
    onDeleteAllData: () -> Unit,
) {
    SectionCard(
        title = stringResource(R.string.settings_section_data),
        modifier = Modifier.testTag("settings_data"),
    ) {
        Text(
            text = stringResource(R.string.settings_data_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onExportCsv,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_export_csv"),
        ) {
            Text(stringResource(R.string.action_export_csv))
        }
        val action = state.dataAction
        val secondary = MaterialTheme.colorScheme.secondary
        val error = MaterialTheme.colorScheme.error
        action.exportedDays?.let { days ->
            DataActionMessage(
                text = stringResource(R.string.settings_export_success, days),
                color = secondary,
                testTag = "settings_export_success",
            )
        }
        if (action.exportFailed) {
            DataActionMessage(
                text = stringResource(R.string.settings_export_error),
                color = error,
                testTag = "settings_export_error",
            )
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onDeleteAllData,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_delete_all"),
        ) {
            Text(stringResource(R.string.action_delete_all_data))
        }
        if (action.dataDeleted) {
            DataActionMessage(
                text = stringResource(R.string.settings_delete_success),
                color = secondary,
                testTag = "settings_delete_success",
            )
        }
        if (action.deleteFailed) {
            DataActionMessage(
                text = stringResource(R.string.settings_delete_error),
                color = error,
                testTag = "settings_delete_error",
            )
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
    SectionCard(
        title = stringResource(R.string.settings_section_diagnostics),
        modifier = Modifier.testTag("settings_diagnostics"),
    ) {
        Text(
            text = stringResource(R.string.settings_privacy_summary),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
private const val CSV_MIME_TYPE = "text/csv"
