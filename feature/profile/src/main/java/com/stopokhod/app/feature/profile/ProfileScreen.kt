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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.core.data.settings.SettingsSpec
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatDecimal
import com.stopokhod.app.core.designsystem.formatInt

@Composable
fun ProfileRoute(
    onOpenInfo: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCalibration: () -> Unit,
    onOpenDebug: () -> Unit = {},
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ProfileScreen(
        state = state,
        onOpenInfo = onOpenInfo,
        onOpenSettings = onOpenSettings,
        onOpenCalibration = onOpenCalibration,
        onOpenDebug = onOpenDebug,
        onGoalChange = viewModel::setGoal,
        onStepLengthChange = viewModel::setStepLength,
        onWeightChange = viewModel::setWeight,
        onSensitivityChange = viewModel::setSensitivity,
    )
}

@Composable
fun ProfileScreen(
    state: ProfileUiState,
    onOpenInfo: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenCalibration: () -> Unit = {},
    onOpenDebug: () -> Unit = {},
    onGoalChange: (Int) -> Unit = {},
    onStepLengthChange: (Float) -> Unit = {},
    onWeightChange: (Float) -> Unit = {},
    onSensitivityChange: (Int) -> Unit = {},
) {
    val locale = currentLocale()

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .testTag("profile_screen")
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
    ) {
        ScreenHeader(
            title = stringResource(R.string.profile_title),
            onInfo = onOpenInfo,
            onInfoLongClick = onOpenDebug,
            onSettings = onOpenSettings,
        )

        if (state.saveFailed) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.profile_save_error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("profile_save_error"),
            )
        }

        Spacer(Modifier.height(8.dp))

        SectionCard(title = stringResource(R.string.profile_section_goal)) {
            SettingSlider(
                title = stringResource(R.string.profile_goal_title),
                value = state.goal.steps.toFloat(),
                spec = SettingsSpec.goal,
                format = { formatInt(it.toInt(), locale) },
                onValueChange = { onGoalChange(it.toInt()) },
                description = stringResource(R.string.profile_goal_desc),
                testTag = "profile_goal",
            )

            Spacer(Modifier.height(8.dp))

            SettingSlider(
                title = stringResource(R.string.profile_step_length_title),
                value = state.stepLength.centimeters,
                spec = SettingsSpec.stepLength,
                format = { formatDecimal(it, locale, decimals = SettingsSpec.stepLength.decimals) },
                onValueChange = onStepLengthChange,
                description = stringResource(R.string.profile_step_length_desc),
                testTag = "profile_step_length",
            )

            Spacer(Modifier.height(8.dp))

            OutlinedButton(
                onClick = onOpenCalibration,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("profile_calibration_button"),
            ) {
                Text(stringResource(R.string.profile_calibration_button))
            }

            Spacer(Modifier.height(8.dp))

            SettingSlider(
                title = stringResource(R.string.profile_weight_title),
                value = state.weight.kilograms,
                spec = SettingsSpec.weight,
                format = { formatDecimal(it, locale, decimals = SettingsSpec.weight.decimals) },
                onValueChange = onWeightChange,
                description = stringResource(R.string.profile_weight_desc),
                testTag = "profile_weight",
            )
        }

        Spacer(Modifier.height(16.dp))

        SectionCard(title = stringResource(R.string.profile_section_sensitivity)) {
            SettingSlider(
                title = stringResource(R.string.profile_sensitivity_level),
                value = state.sensitivity.value.toFloat(),
                spec = SettingsSpec.sensitivity,
                format = { formatInt(it.toInt(), locale) },
                onValueChange = { onSensitivityChange(it.toInt()) },
                description = null,
                testTag = "profile_sensitivity",
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(state.sensitivity.band().descriptionRes()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.profile_sensitivity_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
