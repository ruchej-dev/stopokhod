package com.stopokhod.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.R
import com.stopokhod.app.ui.StepsViewModel
import com.stopokhod.app.ui.components.InfoRow
import com.stopokhod.app.ui.components.ScreenHeader
import com.stopokhod.app.ui.components.SectionCard
import com.stopokhod.app.ui.components.WideInfoRow
import com.stopokhod.app.ui.currentLocale
import com.stopokhod.app.ui.formatDecimal
import com.stopokhod.app.ui.formatInt

@Composable
fun ProfileScreen(
    viewModel: StepsViewModel,
    onOpenSettings: () -> Unit,
) {
    val goal by viewModel.goal.collectAsStateWithLifecycle()
    val weight by viewModel.weight.collectAsStateWithLifecycle()
    val stepLength by viewModel.stepLength.collectAsStateWithLifecycle()
    val sensitivity by viewModel.sensitivity.collectAsStateWithLifecycle()
    val source by viewModel.activeSource.collectAsStateWithLifecycle()
    val locale = currentLocale()

    val capabilities = viewModel.capabilities
    val yes = MaterialTheme.colorScheme.secondary
    val no = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
    ) {
        ScreenHeader(title = stringResource(R.string.profile_title), onSettings = onOpenSettings)

        Spacer(Modifier.height(8.dp))

        SectionCard(title = stringResource(R.string.profile_my_params)) {
            InfoRow(
                title = stringResource(R.string.profile_goal),
                value = pluralStringResource(R.plurals.steps_count, goal.steps, formatInt(goal.steps, locale)),
            )
            InfoRow(
                title = stringResource(R.string.profile_weight),
                value = stringResource(R.string.unit_kg, formatDecimal(weight.kilograms, locale, decimals = 0)),
            )
            InfoRow(
                title = stringResource(R.string.profile_step_length),
                value = stringResource(R.string.unit_cm, formatDecimal(stepLength.centimeters, locale, decimals = 0)),
            )
            InfoRow(
                title = stringResource(R.string.profile_sensitivity),
                value = stringResource(R.string.profile_sensitivity_of_100, sensitivity.value),
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.profile_edit)) }
        }

        Spacer(Modifier.height(16.dp))

        SectionCard(title = stringResource(R.string.profile_device)) {
            WideInfoRow(
                title = stringResource(R.string.profile_source),
                value = stringResource(source.titleRes),
                valueColor = yes,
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
                            capabilities.stepSensorVendor ?: stringResource(R.string.value_none),
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        SectionCard(title = stringResource(R.string.profile_how_it_works)) {
            Text(
                text = stringResource(source.descriptionRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.profile_unused_sensors_note),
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
        value = stringResource(if (available) R.string.value_yes else R.string.value_no),
        valueColor = if (available) yes else no,
    )
}
