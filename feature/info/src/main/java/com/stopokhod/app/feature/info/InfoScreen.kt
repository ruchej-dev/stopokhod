package com.stopokhod.app.feature.info

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.core.designsystem.components.CollapsibleSectionCard
import com.stopokhod.app.core.designsystem.components.InfoRow
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.components.SectionDescription
import com.stopokhod.app.core.designsystem.components.WideInfoRow
import com.stopokhod.app.core.designsystem.descriptionRes
import com.stopokhod.app.core.designsystem.theme.Spacing
import com.stopokhod.app.core.designsystem.titleRes
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.TrackingState
import com.stopokhod.app.core.sensor.DeviceCapabilities
import com.stopokhod.app.core.designsystem.R as DesignR

@Composable
fun InfoRoute(
    onBack: () -> Unit,
    onOpenBatterySettings: () -> Unit = {},
    onOpenSupport: () -> Unit = {},
    viewModel: InfoViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    InfoScreen(
        state = state,
        onBack = onBack,
        onOpenBatterySettings = onOpenBatterySettings,
        onCheckUpdates = viewModel::checkForUpdates,
        onOpenSupport = onOpenSupport,
    )
}

@Composable
fun InfoScreen(
    state: InfoUiState,
    onBack: () -> Unit,
    onOpenBatterySettings: () -> Unit = {},
    onCheckUpdates: () -> Unit = {},
    onOpenSupport: () -> Unit = {},
) {
    val capabilities = state.capabilities
    val source = (state.tracking as? TrackingState.Running)?.source

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .testTag("info_screen")
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
    ) {
        ScreenHeader(
            title = stringResource(R.string.info_title),
            onBack = onBack,
        )

        Spacer(Modifier.height(Spacing.sm))

        HowItWorksSection(
            source = source,
            onOpenBatterySettings = onOpenBatterySettings,
        )

        Spacer(Modifier.height(Spacing.lg))

        WorkoutHelpSection()

        Spacer(Modifier.height(Spacing.lg))

        DeviceSection(capabilities = capabilities, source = source)

        Spacer(Modifier.height(Spacing.lg))

        AboutSection(state = state.about, onCheckUpdates = onCheckUpdates, onOpenSupport = onOpenSupport)
    }
}

@Composable
private fun HowItWorksSection(
    source: StepSourceType?,
    onOpenBatterySettings: () -> Unit,
) {
    CollapsibleSectionCard(
        title = stringResource(R.string.info_section_how_it_works),
        testTag = "info_how_it_works",
        initiallyExpanded = true,
    ) {
        InfoParagraph(
            text =
                source?.let { stringResource(it.descriptionRes()) }
                    ?: stringResource(R.string.info_tracking_off_desc),
            testTag = "info_source_desc",
        )
        Spacer(Modifier.height(Spacing.sm))
        InfoParagraph(
            text = stringResource(R.string.info_history_note),
            testTag = "info_history_note",
        )
        Spacer(Modifier.height(Spacing.sm))
        InfoParagraph(
            text = stringResource(R.string.info_battery_note),
            testTag = "info_battery_note",
        )
        Spacer(Modifier.height(Spacing.md))
        OutlinedButton(
            onClick = onOpenBatterySettings,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("info_battery_settings"),
        ) {
            Text(stringResource(R.string.action_open_battery_settings))
        }
    }
}

@Composable
private fun InfoParagraph(
    text: String,
    testTag: String,
) {
    SectionDescription(
        text = text,
        modifier = Modifier.testTag(testTag),
    )
}

@Composable
private fun DeviceSection(
    capabilities: DeviceCapabilities,
    source: StepSourceType?,
) {
    val yes = MaterialTheme.colorScheme.secondary
    val no = MaterialTheme.colorScheme.onSurfaceVariant
    SectionCard(
        title = stringResource(R.string.info_section_device),
        modifier = Modifier.testTag("info_device"),
    ) {
        WideInfoRow(
            title = stringResource(R.string.info_source),
            value = source?.let { stringResource(it.titleRes()) } ?: stringResource(DesignR.string.value_none),
            valueColor = if (source != null) yes else no,
        )
        CapabilityRow(stringResource(R.string.info_has_step_counter), capabilities.hasStepCounter, yes, no)
        CapabilityRow(stringResource(R.string.info_has_step_detector), capabilities.hasStepDetector, yes, no)
        CapabilityRow(stringResource(R.string.info_has_accelerometer), capabilities.hasAccelerometer, yes, no)
        CapabilityRow(
            stringResource(R.string.info_has_significant_motion),
            capabilities.hasSignificantMotion,
            yes,
            no,
        )
        Spacer(Modifier.height(Spacing.sm))
        SectionDescription(
            text = stringResource(R.string.info_unused_sensors_note),
            modifier = Modifier.testTag("info_unused_sensors_note"),
        )

        capabilities.stepSensorName?.let { name ->
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text =
                    stringResource(
                        R.string.info_sensor_info,
                        name,
                        capabilities.stepSensorVendor ?: stringResource(DesignR.string.value_none),
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CapabilityRow(
    title: String,
    available: Boolean,
    yes: Color,
    no: Color,
) {
    InfoRow(
        title = title,
        value = stringResource(if (available) DesignR.string.value_yes else DesignR.string.value_no),
        valueColor = if (available) yes else no,
    )
}

@Composable
private fun AboutSection(
    state: AboutUiState,
    onCheckUpdates: () -> Unit,
    onOpenSupport: () -> Unit = {},
) {
    val uriHandler = LocalUriHandler.current
    val checking = state.updateStatus == UpdateStatus.CHECKING
    SectionCard(
        title = stringResource(R.string.info_section_about),
        modifier = Modifier.testTag("info_about"),
    ) {
        Text(
            text =
                stringResource(
                    R.string.info_about_version,
                    state.version.ifBlank { stringResource(DesignR.string.value_none) },
                ),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag("info_about_version"),
        )
        Spacer(Modifier.height(Spacing.sm))
        InfoParagraph(
            text = stringResource(R.string.info_about_update_desc),
            testTag = "info_about_update_desc",
        )
        Spacer(Modifier.height(Spacing.md))
        OutlinedButton(
            onClick = onCheckUpdates,
            enabled = !checking,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("info_check_updates"),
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
        Spacer(Modifier.height(Spacing.md))
        OutlinedButton(
            onClick = onOpenSupport,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("info_support"),
        ) {
            Text(stringResource(R.string.info_support_project))
        }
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
                text = stringResource(R.string.info_update_up_to_date),
                color = secondary,
                testTag = "info_update_up_to_date",
            )
        }

        UpdateStatus.UPDATE_AVAILABLE -> {
            AboutMessage(
                text = stringResource(R.string.info_update_available, state.latestVersion.orEmpty()),
                color = secondary,
                testTag = "info_update_available",
            )
            val url = state.releaseUrl
            if (!url.isNullOrBlank()) {
                Spacer(Modifier.height(Spacing.sm))
                OutlinedButton(
                    onClick = { onOpenRelease(url) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("info_open_release"),
                ) {
                    Text(stringResource(R.string.action_open_release))
                }
            }
        }

        UpdateStatus.FAILED -> {
            AboutMessage(
                text = stringResource(R.string.info_update_check_error),
                color = MaterialTheme.colorScheme.error,
                testTag = "info_update_check_error",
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
private fun WorkoutHelpSection() {
    CollapsibleSectionCard(
        title = stringResource(R.string.info_section_workout),
        testTag = "info_workout_help",
    ) {
        listOf(
            R.string.info_workout_modes,
            R.string.info_workout_calibration,
            R.string.info_workout_route,
            R.string.info_workout_gps_distance,
            R.string.info_workout_map,
        ).forEachIndexed { index, textRes ->
            if (index > 0) Spacer(Modifier.height(Spacing.sm))
            InfoParagraph(
                text = stringResource(textRes),
                testTag = "info_workout_help_$index",
            )
        }
    }
}
