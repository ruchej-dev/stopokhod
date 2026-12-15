package com.stopokhod.app.feature.workout

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.stopokhod.app.core.designsystem.components.SectionCard

/** Debug-only panel that adds two sample routes to workout history (docs/AUDIT.md L10). */
@Composable
internal fun DebugRouteSection(onAddTestRoutes: () -> Unit) {
    SectionCard(
        title = stringResource(R.string.workout_debug_title),
        modifier = Modifier.fillMaxWidth().testTag("workout_debug_routes"),
    ) {
        Text(
            text = stringResource(R.string.workout_debug_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onAddTestRoutes,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("workout_debug_add_routes"),
        ) {
            Text(stringResource(R.string.workout_debug_add_routes))
        }
    }
}
