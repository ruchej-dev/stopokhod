package com.stopokhod.app.feature.workout

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource

/** Confirmation dialogs of the Workout tab: delete one session or clear the whole history. */
@Composable
internal fun WorkoutDialogs(
    pendingDeleteId: Long?,
    confirmClearHistory: Boolean,
    actions: WorkoutActions,
    onDismissDelete: () -> Unit,
    onDismissClear: () -> Unit,
) {
    pendingDeleteId?.let { id ->
        DeleteWorkoutDialog(
            confirmTag = "workout_delete_confirm",
            cancelTag = "workout_delete_cancel",
            onConfirm = {
                onDismissDelete()
                actions.onDeleteSession(id)
            },
            onDismiss = onDismissDelete,
        )
    }
    if (confirmClearHistory) {
        ClearHistoryDialog(
            onConfirm = {
                onDismissClear()
                actions.onDeleteAll()
            },
            onDismiss = onDismissClear,
        )
    }
}

@Composable
internal fun DeleteWorkoutDialog(
    confirmTag: String,
    cancelTag: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.workout_delete_title)) },
        text = { Text(stringResource(R.string.workout_delete_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag(confirmTag)) {
                Text(stringResource(R.string.workout_delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag(cancelTag)) {
                Text(stringResource(R.string.workout_cancel))
            }
        },
    )
}

@Composable
private fun ClearHistoryDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.workout_history_clear_title)) },
        text = { Text(stringResource(R.string.workout_history_clear_body)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("workout_history_clear_confirm"),
            ) {
                Text(stringResource(R.string.workout_delete))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("workout_history_clear_cancel"),
            ) {
                Text(stringResource(R.string.workout_cancel))
            }
        },
    )
}
