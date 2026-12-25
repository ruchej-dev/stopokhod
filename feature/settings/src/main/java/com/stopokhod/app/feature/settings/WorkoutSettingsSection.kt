package com.stopokhod.app.feature.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.stopokhod.app.core.designsystem.components.HelpSection
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.components.SwitchRow
import com.stopokhod.app.core.designsystem.theme.Spacing

/**
 * "Workout" settings block: motion recording used to validate GPS and detect transport, plus
 * in-workout reminders. Kept visible and separate from map settings so it is easy to find.
 */
@Composable
internal fun WorkoutSettingsSection(
    state: SettingsUiState,
    onRecordAccelerometerChange: (Boolean) -> Unit,
    onHighFrequencyMotionEnabledChange: (Boolean) -> Unit,
    onWorkoutRemindersEnabledChange: (Boolean) -> Unit,
) {
    SectionCard(
        title = stringResource(R.string.settings_section_workout),
        modifier = Modifier.testTag("settings_workout"),
        helpSections =
            listOf(
                HelpSection(
                    title = stringResource(R.string.settings_help_workout_title),
                    body = stringResource(R.string.settings_help_workout_body),
                ),
            ),
    ) {
        SwitchRow(
            title = stringResource(R.string.settings_accelerometer_title),
            description = stringResource(R.string.settings_accelerometer_desc),
            checked = state.recordAccelerometer,
            onCheckedChange = onRecordAccelerometerChange,
            testTag = "settings_accelerometer",
        )
        Spacer(Modifier.height(Spacing.md))
        SwitchRow(
            title = stringResource(R.string.settings_accelerometer_high_freq_title),
            description = stringResource(R.string.settings_accelerometer_high_freq_desc),
            checked = state.highFrequencyMotionEnabled,
            onCheckedChange = onHighFrequencyMotionEnabledChange,
            enabled = state.recordAccelerometer,
            testTag = "settings_accelerometer_high_freq",
        )
        Spacer(Modifier.height(Spacing.md))
        SwitchRow(
            title = stringResource(R.string.settings_workout_reminders_title),
            description = stringResource(R.string.settings_workout_reminders_desc),
            checked = state.workoutRemindersEnabled,
            onCheckedChange = onWorkoutRemindersEnabledChange,
            testTag = "settings_workout_reminders",
        )
    }
}
