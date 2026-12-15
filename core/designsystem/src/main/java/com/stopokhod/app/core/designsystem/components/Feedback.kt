package com.stopokhod.app.core.designsystem.components

import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * Snackbar host with a stable test tag on the snackbar surface, used for save failures that must
 * stay visible regardless of scroll position.
 */
@Composable
fun TaggedSnackbarHost(
    hostState: SnackbarHostState,
    tag: String,
    modifier: Modifier = Modifier,
) {
    SnackbarHost(hostState = hostState, modifier = modifier) { data ->
        Snackbar(modifier = Modifier.testTag(tag)) {
            Text(data.visuals.message)
        }
    }
}
