package com.stopokhod.app.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.R
import com.stopokhod.app.data.AppIcon
import com.stopokhod.app.data.Sensitivity
import com.stopokhod.app.ui.StepsViewModel
import com.stopokhod.app.ui.components.ScreenHeader
import com.stopokhod.app.ui.components.SectionCard
import com.stopokhod.app.ui.components.SettingSlider
import com.stopokhod.app.ui.currentLocale
import com.stopokhod.app.ui.formatDecimal
import com.stopokhod.app.ui.formatInt

@Composable
fun SettingsScreen(
    viewModel: StepsViewModel,
    onBack: () -> Unit,
) {
    val goal by viewModel.goal.collectAsStateWithLifecycle()
    val weight by viewModel.weightKg.collectAsStateWithLifecycle()
    val stepLength by viewModel.stepLengthCm.collectAsStateWithLifecycle()
    val sensitivity by viewModel.sensitivity.collectAsStateWithLifecycle()
    val appIcon by viewModel.appIcon.collectAsStateWithLifecycle()
    val iconChangeFailed by viewModel.iconChangeFailed.collectAsStateWithLifecycle()
    val saveFailed by viewModel.settingsSaveFailed.collectAsStateWithLifecycle()
    val locale = currentLocale()

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
    ) {
        ScreenHeader(title = stringResource(R.string.settings_title), onBack = onBack)

        if (saveFailed) {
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
                value = goal.toFloat(),
                range = 1_000f..30_000f,
                steps = 57,
                format = { formatInt(it.toInt(), locale) },
                onValueChange = { viewModel.setGoal(it.toInt()) },
                description = stringResource(R.string.settings_goal_desc),
            )

            Spacer(Modifier.height(8.dp))

            SettingSlider(
                title = stringResource(R.string.settings_step_length_title),
                value = stepLength,
                range = 40f..120f,
                steps = 79,
                format = { formatDecimal(it, locale, decimals = 0) },
                onValueChange = { viewModel.setStepLengthCm(it) },
                description = stringResource(R.string.settings_step_length_desc),
            )

            Spacer(Modifier.height(8.dp))

            SettingSlider(
                title = stringResource(R.string.settings_weight_title),
                value = weight,
                range = 30f..150f,
                steps = 119,
                format = { formatDecimal(it, locale, decimals = 0) },
                onValueChange = { viewModel.setWeightKg(it) },
                description = stringResource(R.string.settings_weight_desc),
            )
        }

        Spacer(Modifier.height(16.dp))

        SectionCard(title = stringResource(R.string.settings_section_sensitivity)) {
            SettingSlider(
                title = stringResource(R.string.settings_sensitivity_level),
                value = sensitivity.toFloat(),
                range = Sensitivity.MIN.toFloat()..Sensitivity.MAX.toFloat(),
                steps = Sensitivity.MAX - Sensitivity.MIN - 1,
                format = { it.toInt().toString() },
                onValueChange = { viewModel.setSensitivity(it.toInt()) },
                description = null,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text =
                    stringResource(
                        when {
                            sensitivity <= 33 -> R.string.settings_sensitivity_low
                            sensitivity >= 67 -> R.string.settings_sensitivity_high
                            else -> R.string.settings_sensitivity_medium
                        },
                    ),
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
                            selected = appIcon == icon,
                            onSelect = { viewModel.setAppIcon(icon) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            if (iconChangeFailed) {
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
            onClick = { viewModel.resetToday() },
            modifier = Modifier.fillMaxWidth(),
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
    val title = stringResource(icon.titleRes)

    Column(
        modifier =
            modifier
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onSelect)
                .padding(vertical = 10.dp),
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
                painter = painterResource(icon.preview),
                contentDescription = title,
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
