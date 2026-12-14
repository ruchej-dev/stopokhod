package com.stopokhod.app.feature.profile

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.core.designsystem.components.InfoRow
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.components.WideInfoRow
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.descriptionRes
import com.stopokhod.app.core.designsystem.formatDecimal
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.designsystem.titleRes
import com.stopokhod.app.core.model.TrackingState
import com.stopokhod.app.core.designsystem.R as DesignR

@Composable
fun ProfileRoute(
    onOpenSettings: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ProfileScreen(state = state, onOpenSettings = onOpenSettings)
}

@Composable
fun ProfileScreen(
    state: ProfileUiState,
    onOpenSettings: () -> Unit,
) {
    val locale = currentLocale()

    val yes = MaterialTheme.colorScheme.secondary
    val no = MaterialTheme.colorScheme.onSurfaceVariant
    val capabilities = state.capabilities
    val source = (state.tracking as? TrackingState.Running)?.source

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .testTag("profile_screen")
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
    ) {
        ScreenHeader(title = stringResource(R.string.profile_title), onSettings = onOpenSettings)

        Spacer(Modifier.height(8.dp))

        SectionCard(title = stringResource(R.string.profile_my_params)) {
            InfoRow(
                title = stringResource(R.string.profile_goal),
                value =
                    pluralStringResource(
                        DesignR.plurals.steps_count,
                        state.goal.steps,
                        formatInt(state.goal.steps, locale),
                    ),
            )
            InfoRow(
                title = stringResource(R.string.profile_weight),
                value =
                    stringResource(
                        DesignR.string.unit_kg,
                        formatDecimal(state.weight.kilograms, locale, decimals = 0),
                    ),
            )
            InfoRow(
                title = stringResource(R.string.profile_step_length),
                value =
                    stringResource(
                        DesignR.string.unit_cm,
                        formatDecimal(state.stepLength.centimeters, locale, decimals = 0),
                    ),
            )
            InfoRow(
                title = stringResource(R.string.profile_sensitivity),
                value = stringResource(R.string.profile_sensitivity_of_100, state.sensitivity.value),
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.profile_edit)) }
        }

        Spacer(Modifier.height(16.dp))

        SectionCard(title = stringResource(R.string.profile_device)) {
            WideInfoRow(
                title = stringResource(R.string.profile_source),
                value = source?.let { stringResource(it.titleRes()) } ?: stringResource(DesignR.string.value_none),
                valueColor = if (source != null) yes else no,
            )
            CapabilityRow(stringResource(R.string.profile_has_step_counter), capabilities.hasStepCounter, yes, no)
            CapabilityRow(stringResource(R.string.profile_has_step_detector), capabilities.hasStepDetector, yes, no)
            CapabilityRow(stringResource(R.string.profile_has_accelerometer), capabilities.hasAccelerometer, yes, no)
            CapabilityRow(
                stringResource(R.string.profile_has_significant_motion),
                capabilities.hasSignificantMotion,
                yes,
                no,
            )
            CapabilityRow(stringResource(R.string.profile_has_gyroscope), capabilities.hasGyroscope, yes, no)
            CapabilityRow(stringResource(R.string.profile_has_heart_rate), capabilities.hasHeartRate, yes, no)

            capabilities.stepSensorName?.let { name ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text =
                        stringResource(
                            R.string.profile_sensor_info,
                            name,
                            capabilities.stepSensorVendor ?: stringResource(DesignR.string.value_none),
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        SectionCard(title = stringResource(R.string.profile_how_it_works)) {
            Text(
                text =
                    source?.let { stringResource(it.descriptionRes()) }
                        ?: stringResource(R.string.profile_tracking_off_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.profile_unused_sensors_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.profile_history_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("profile_history_note"),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.profile_battery_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("profile_battery_note"),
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
