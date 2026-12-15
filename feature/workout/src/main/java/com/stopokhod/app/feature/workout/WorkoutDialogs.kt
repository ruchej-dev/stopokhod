package com.stopokhod.app.feature.workout

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.stopokhod.app.core.model.WorkoutSessionSpec

/** Confirmation dialog shown when a workout is moved to the trash from its detail screen. */
@Composable
internal fun TrashWorkoutDialog(
    confirmTag: String,
    cancelTag: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.workout_trash_title)) },
        text = { Text(stringResource(R.string.workout_trash_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag(confirmTag)) {
                Text(stringResource(R.string.workout_trash_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag(cancelTag)) {
                Text(stringResource(R.string.workout_cancel))
            }
        },
    )
}

/** Rename dialog of a saved workout; the repository normalizes the final name. */
@Composable
internal fun RenameWorkoutDialog(
    initialName: String?,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable(initialName) { mutableStateOf(initialName.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("workout_rename_dialog"),
        title = { Text(stringResource(R.string.workout_rename_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { value ->
                    name = value.take(WorkoutSessionSpec.NAME_MAX_LENGTH)
                },
                label = { Text(stringResource(R.string.workout_rename_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("workout_rename_input"),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name) },
                modifier = Modifier.testTag("workout_rename_save"),
            ) {
                Text(stringResource(R.string.workout_rename_save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("workout_rename_cancel"),
            ) {
                Text(stringResource(R.string.workout_cancel))
            }
        },
    )
}
