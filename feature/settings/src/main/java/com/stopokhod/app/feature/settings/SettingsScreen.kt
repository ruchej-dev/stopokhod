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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.core.data.diagnostics.CrashComponent
import com.stopokhod.app.core.designsystem.components.ActionRow
import com.stopokhod.app.core.designsystem.components.CollapsibleSectionCard
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.components.SectionDescription
import com.stopokhod.app.core.designsystem.components.SwitchRow
import com.stopokhod.app.core.designsystem.components.TaggedSnackbarHost
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatDate
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.designsystem.formatTimestamp
import com.stopokhod.app.core.designsystem.theme.Dimensions
import com.stopokhod.app.core.designsystem.theme.Spacing
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.AppLanguage
import com.stopokhod.app.core.model.DistanceUnit
import com.stopokhod.app.core.model.MapProvider
import com.stopokhod.app.core.model.RouteDetail
import java.util.Locale

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onOpenHealthConnect: () -> Unit = {},
    onOpenDataDeletion: () -> Unit = {},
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
    val dataExportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(JSON_MIME_TYPE)) { uri ->
            if (uri != null) viewModel.exportDataJson(uri.toString())
        }
    val routesExportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(GPX_MIME_TYPE)) { uri ->
            if (uri != null) viewModel.exportAllRoutesGpx(uri.toString())
        }
    SettingsScreen(
        state = state,
        onBack = onBack,
        onAppIconSelect = viewModel::setAppIcon,
        onDistanceUnitChange = viewModel::setDistanceUnit,
        onLanguageSelect = viewModel::setAppLanguage,
        onCrashReportsOptOutChange = viewModel::setCrashReportsOptOut,
        onAnalyticsOptInChange = viewModel::setAnalyticsOptIn,
        onClearCrashReport = viewModel::clearCrashReport,
        onExportCsv = { exportLauncher.launch(viewModel.suggestedExportFileName()) },
        onExportDataJson = { dataExportLauncher.launch(viewModel.suggestedDataExportFileName()) },
        onExportAllRoutes = { routesExportLauncher.launch(viewModel.suggestedAllRoutesFileName()) },
        onOpenDataDeletion = onOpenDataDeletion,
        onImportCsv = { importLauncher.launch(IMPORT_MIME_TYPES) },
        onConfirmImport = viewModel::confirmImport,
        onCancelImport = viewModel::cancelImport,
        onOpenHealthConnect = onOpenHealthConnect,
        onMapProviderSelect = viewModel::setMapProvider,
        onRouteDetailSelect = viewModel::setRouteDetail,
        onRouteCorrectionEnabledChange = viewModel::setRouteCorrectionEnabled,
        onCartoApiKeyChange = viewModel::setCartoApiKey,
        onGoogleApiKeyChange = viewModel::setGoogleApiKey,
    )
}

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onAppIconSelect: (AppIcon) -> Unit,
    onLanguageSelect: (AppLanguage) -> Unit = {},
    onDistanceUnitChange: (DistanceUnit) -> Unit = {},
    onCrashReportsOptOutChange: (Boolean) -> Unit = {},
    onAnalyticsOptInChange: (Boolean) -> Unit = {},
    onClearCrashReport: () -> Unit = {},
    onExportCsv: () -> Unit = {},
    onExportDataJson: () -> Unit = {},
    onExportAllRoutes: () -> Unit = {},
    onOpenDataDeletion: () -> Unit = {},
    onImportCsv: () -> Unit = {},
    onConfirmImport: () -> Unit = {},
    onCancelImport: () -> Unit = {},
    onOpenHealthConnect: () -> Unit = {},
    onMapProviderSelect: (MapProvider) -> Unit = {},
    onRouteDetailSelect: (RouteDetail) -> Unit = {},
    onRouteCorrectionEnabledChange: (Boolean) -> Unit = {},
    onCartoApiKeyChange: (String) -> Unit = {},
    onGoogleApiKeyChange: (String) -> Unit = {},
) {
    val locale = currentLocale()
    val pendingImport = state.pendingImport
    val snackbarHostState = remember { SnackbarHostState() }
    val saveError = stringResource(R.string.settings_save_error)
    LaunchedEffect(state.saveFailed) {
        if (state.saveFailed) snackbarHostState.showSnackbar(saveError)
    }

    Scaffold(
        snackbarHost = { TaggedSnackbarHost(snackbarHostState, tag = "settings_save_error") },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .testTag("settings_screen")
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Dimensions.screenHorizontal)
                    .padding(bottom = Spacing.xxl),
        ) {
            ScreenHeader(title = stringResource(R.string.settings_title), onBack = onBack)

            Spacer(Modifier.height(Spacing.xs))

            GroupHeader(stringResource(R.string.settings_group_appearance))
            LanguageSection(state = state, onLanguageSelect = onLanguageSelect)
            Spacer(Modifier.height(Spacing.md))
            UnitsSection(state = state, onDistanceUnitChange = onDistanceUnitChange)
            Spacer(Modifier.height(Spacing.md))
            IconSection(state = state, onAppIconSelect = onAppIconSelect)

            Spacer(Modifier.height(Spacing.xl))

            GroupHeader(stringResource(R.string.settings_group_data))
            HealthConnectSection(onOpenHealthConnect = onOpenHealthConnect)
            Spacer(Modifier.height(Spacing.md))
            DataSection(
                state = state,
                onExportCsv = onExportCsv,
                onExportDataJson = onExportDataJson,
                onExportAllRoutes = onExportAllRoutes,
                onImportCsv = onImportCsv,
                onOpenDataDeletion = onOpenDataDeletion,
            )

            Spacer(Modifier.height(Spacing.xl))

            MapSettingsSection(
                state = state,
                onMapProviderSelect = onMapProviderSelect,
                onRouteDetailSelect = onRouteDetailSelect,
                onRouteCorrectionEnabledChange = onRouteCorrectionEnabledChange,
                onCartoApiKeyChange = onCartoApiKeyChange,
                onGoogleApiKeyChange = onGoogleApiKeyChange,
            )

            Spacer(Modifier.height(Spacing.lg))

            DiagnosticsSection(
                state = state,
                locale = locale,
                onCrashReportsOptOutChange = onCrashReportsOptOutChange,
                onAnalyticsOptInChange = onAnalyticsOptInChange,
                onClearCrashReport = onClearCrashReport,
            )
        }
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
}

@Composable
private fun GroupHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = Spacing.xs, top = Spacing.sm, bottom = Spacing.xs),
    )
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
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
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
            Spacer(Modifier.height(Spacing.xs))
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
private fun UnitsSection(
    state: SettingsUiState,
    onDistanceUnitChange: (DistanceUnit) -> Unit,
) {
    SectionCard(
        title = stringResource(R.string.settings_section_units),
        modifier = Modifier.testTag("settings_units"),
    ) {
        Text(
            text = stringResource(R.string.settings_distance_unit_title),
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(Spacing.xs))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            FilterChip(
                selected = state.distanceUnit == DistanceUnit.KM,
                onClick = { onDistanceUnitChange(DistanceUnit.KM) },
                label = { Text(stringResource(R.string.settings_distance_km)) },
                modifier = Modifier.testTag("settings_distance_km"),
            )
            FilterChip(
                selected = state.distanceUnit == DistanceUnit.METERS,
                onClick = { onDistanceUnitChange(DistanceUnit.METERS) },
                label = { Text(stringResource(R.string.settings_distance_m)) },
                modifier = Modifier.testTag("settings_distance_m"),
            )
        }
    }
}

@Composable
private fun IconSection(
    state: SettingsUiState,
    onAppIconSelect: (AppIcon) -> Unit,
) {
    SectionCard(title = stringResource(R.string.settings_section_icon)) {
        SectionDescription(
            text = stringResource(R.string.settings_icon_desc),
            modifier = Modifier.testTag("settings_icon_desc"),
        )
        Spacer(Modifier.height(Spacing.md))
        AppIcon.entries.chunked(2).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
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
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text = stringResource(R.string.settings_icon_error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("settings_icon_error"),
            )
        }
    }
}

@Composable
private fun DataSection(
    state: SettingsUiState,
    onExportCsv: () -> Unit,
    onExportDataJson: () -> Unit,
    onExportAllRoutes: () -> Unit,
    onImportCsv: () -> Unit,
    onOpenDataDeletion: () -> Unit,
) {
    SectionCard(
        title = stringResource(R.string.settings_section_data),
        modifier = Modifier.testTag("settings_data"),
    ) {
        SectionDescription(
            text = stringResource(R.string.settings_data_desc),
            modifier = Modifier.testTag("settings_data_desc"),
        )
        Spacer(Modifier.height(Spacing.xs))
        DataExportRows(
            onExportCsv = onExportCsv,
            onExportDataJson = onExportDataJson,
            onExportAllRoutes = onExportAllRoutes,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ActionRow(
            title = stringResource(R.string.action_import_csv),
            onClick = onImportCsv,
            showChevron = false,
            leadingIcon = {
                Icon(
                    painter = painterResource(R.drawable.ic_import_csv),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            modifier = Modifier.testTag("settings_import_csv"),
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ActionRow(
            title = stringResource(R.string.settings_data_deletion_title),
            description = stringResource(R.string.settings_data_deletion_desc),
            onClick = onOpenDataDeletion,
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            modifier = Modifier.testTag("settings_data_deletion"),
        )
        DataActionMessages(action = state.dataAction)
    }
}

@Composable
private fun DataExportRows(
    onExportCsv: () -> Unit,
    onExportDataJson: () -> Unit,
    onExportAllRoutes: () -> Unit,
) {
    ActionRow(
        title = stringResource(R.string.action_export_csv),
        onClick = onExportCsv,
        showChevron = false,
        leadingIcon = {
            Icon(
                painter = painterResource(R.drawable.ic_export_csv),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        modifier = Modifier.testTag("settings_export_csv"),
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    ActionRow(
        title = stringResource(R.string.action_export_all_json),
        onClick = onExportDataJson,
        showChevron = false,
        modifier = Modifier.testTag("settings_export_json"),
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    ActionRow(
        title = stringResource(R.string.action_export_all_routes),
        onClick = onExportAllRoutes,
        showChevron = false,
        modifier = Modifier.testTag("settings_export_routes"),
    )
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
    FullExportMessages(action = action)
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
}

@Composable
private fun FullExportMessages(action: DataActionState) {
    action.exportedWorkouts?.let { workouts ->
        DataActionMessage(
            text = stringResource(R.string.settings_export_json_success, workouts),
            color = MaterialTheme.colorScheme.secondary,
            testTag = "settings_export_json_success",
        )
    }
    if (action.dataExportFailed) {
        DataActionMessage(
            text = stringResource(R.string.settings_export_json_error),
            color = MaterialTheme.colorScheme.error,
            testTag = "settings_export_json_error",
        )
    }
    action.exportedRoutes?.let { routes ->
        DataActionMessage(
            text = stringResource(R.string.settings_export_routes_success, routes),
            color = MaterialTheme.colorScheme.secondary,
            testTag = "settings_export_routes_success",
        )
    }
    if (action.routesExportFailed) {
        DataActionMessage(
            text = stringResource(R.string.settings_export_routes_error),
            color = MaterialTheme.colorScheme.error,
            testTag = "settings_export_routes_error",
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
        Spacer(Modifier.height(Spacing.md))
        OutlinedButton(
            onClick = onOpenHealthConnect,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(
                        min = Dimensions.touchTarget,
                    ).testTag("settings_health_connect"),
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
    Spacer(Modifier.height(Spacing.xs + Spacing.xxs))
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
                .heightIn(min = Dimensions.touchTarget)
                .padding(vertical = Spacing.sm)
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
        Spacer(Modifier.height(Spacing.xs + Spacing.xxs))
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
    locale: Locale,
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
        Spacer(Modifier.height(Spacing.sm))
        SwitchRow(
            title = stringResource(R.string.settings_crash_reports_title),
            description = stringResource(R.string.settings_crash_reports_desc),
            checked = !state.crashReportsOptOut,
            onCheckedChange = { checked -> onCrashReportsOptOutChange(!checked) },
            testTag = "settings_crash_reports",
        )
        SwitchRow(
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
    locale: Locale,
    onClearCrashReport: () -> Unit,
) {
    Spacer(Modifier.height(Spacing.md))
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
    Spacer(Modifier.height(Spacing.xs))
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
    Spacer(Modifier.height(Spacing.sm))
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
    Spacer(Modifier.height(Spacing.sm))
    OutlinedButton(
        onClick = onClearCrashReport,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = Dimensions.touchTarget)
                .testTag("settings_crash_clear"),
    ) {
        Text(stringResource(R.string.settings_crash_clear))
    }
}

private const val MAX_CRASH_REPORT_LINES = 12
private val IMPORT_MIME_TYPES = arrayOf("text/*", "application/csv", "application/vnd.ms-excel")

private const val CSV_MIME_TYPE = "text/csv"
private const val JSON_MIME_TYPE = "application/json"
private const val GPX_MIME_TYPE = "application/gpx+xml"
