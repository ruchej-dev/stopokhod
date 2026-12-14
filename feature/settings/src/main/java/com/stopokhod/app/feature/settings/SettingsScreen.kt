package com.stopokhod.app.feature.settings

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.core.data.settings.SettingsSpec
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatDecimal
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.model.AppIcon

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsScreen(
        state = state,
        onBack = onBack,
        onGoalChange = viewModel::setGoal,
        onStepLengthChange = viewModel::setStepLength,
        onWeightChange = viewModel::setWeight,
        onSensitivityChange = viewModel::setSensitivity,
        onAppIconSelect = viewModel::setAppIcon,
        onResetToday = viewModel::resetToday,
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
) {
    val locale = currentLocale()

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

        OutlinedButton(
            onClick = onResetToday,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_reset_today"),
        ) {
            Text(stringResource(R.string.action_reset_today))
        }
    }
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
