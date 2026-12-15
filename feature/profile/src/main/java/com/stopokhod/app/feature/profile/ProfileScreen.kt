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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.core.data.settings.SettingsSpec
import com.stopokhod.app.core.designsystem.components.ActionRow
import com.stopokhod.app.core.designsystem.components.CollapsibleSectionCard
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.components.TaggedSnackbarHost
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatDecimal
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.designsystem.theme.Dimensions
import com.stopokhod.app.core.designsystem.theme.Spacing

@Composable
fun ProfileRoute(
    onOpenInfo: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCalibration: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ProfileScreen(
        state = state,
        onOpenInfo = onOpenInfo,
        onOpenSettings = onOpenSettings,
        onOpenCalibration = onOpenCalibration,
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
    onGoalChange: (Int) -> Unit = {},
    onStepLengthChange: (Float) -> Unit = {},
    onWeightChange: (Float) -> Unit = {},
    onSensitivityChange: (Int) -> Unit = {},
) {
    val locale = currentLocale()
    val snackbarHostState = remember { SnackbarHostState() }
    val saveError = stringResource(R.string.profile_save_error)
    LaunchedEffect(state.saveFailed) {
        if (state.saveFailed) snackbarHostState.showSnackbar(saveError)
    }

    Scaffold(
        snackbarHost = { TaggedSnackbarHost(snackbarHostState, tag = "profile_save_error") },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .testTag("profile_screen")
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Dimensions.screenHorizontal)
                    .padding(bottom = Spacing.xxl),
        ) {
            ScreenHeader(title = stringResource(R.string.profile_title))

            Spacer(Modifier.height(Spacing.sm))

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

                Spacer(Modifier.height(Spacing.sm))

                SettingSlider(
                    title = stringResource(R.string.profile_step_length_title),
                    value = state.stepLength.centimeters,
                    spec = SettingsSpec.stepLength,
                    format = { formatDecimal(it, locale, decimals = SettingsSpec.stepLength.decimals) },
                    onValueChange = onStepLengthChange,
                    description = stringResource(R.string.profile_step_length_desc),
                    testTag = "profile_step_length",
                )

                Spacer(Modifier.height(Spacing.sm))

                SettingSlider(
                    title = stringResource(R.string.profile_weight_title),
                    value = state.weight.kilograms,
                    spec = SettingsSpec.weight,
                    format = { formatDecimal(it, locale, decimals = SettingsSpec.weight.decimals) },
                    onValueChange = onWeightChange,
                    description = stringResource(R.string.profile_weight_desc),
                    testTag = "profile_weight",
                )

                Spacer(Modifier.height(Spacing.md))

                OutlinedButton(
                    onClick = onOpenCalibration,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = Dimensions.touchTarget)
                            .testTag("profile_calibration_button"),
                ) {
                    Text(stringResource(R.string.profile_calibration_button))
                }
            }

            Spacer(Modifier.height(Spacing.lg))

            CollapsibleSectionCard(
                title = stringResource(R.string.profile_section_sensitivity),
                testTag = "profile_sensitivity_section",
                initiallyExpanded = false,
            ) {
                SettingSlider(
                    title = stringResource(R.string.profile_sensitivity_level),
                    value = state.sensitivity.value.toFloat(),
                    spec = SettingsSpec.sensitivity,
                    format = { formatInt(it.toInt(), locale) },
                    onValueChange = { onSensitivityChange(it.toInt()) },
                    description = null,
                    testTag = "profile_sensitivity",
                )
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = stringResource(state.sensitivity.band().descriptionRes()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Spacing.sm))
                Text(
                    text = stringResource(R.string.profile_sensitivity_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(Spacing.lg))

            SectionCard(title = stringResource(R.string.profile_section_more)) {
                ActionRow(
                    title = stringResource(R.string.profile_open_settings),
                    description = stringResource(R.string.profile_open_settings_desc),
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("profile_open_settings"),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ActionRow(
                    title = stringResource(R.string.profile_open_info),
                    description = stringResource(R.string.profile_open_info_desc),
                    onClick = onOpenInfo,
                    modifier = Modifier.testTag("profile_open_info"),
                )
            }
        }
    }
}
