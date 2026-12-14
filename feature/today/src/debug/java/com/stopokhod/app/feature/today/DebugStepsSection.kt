package com.stopokhod.app.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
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

/** Debug-only demo panel: synthetic steps go through the same repository path as real ones. */
@Composable
internal fun DebugStepsSection(onAddSteps: (Int) -> Unit) {
    SectionCard(
        title = stringResource(R.string.today_debug_title),
        modifier = Modifier.testTag("today_debug"),
    ) {
        Text(
            text = stringResource(R.string.today_debug_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { onAddSteps(500) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("today_debug_500"),
            ) { Text(stringResource(R.string.today_debug_add_500)) }
            OutlinedButton(
                onClick = { onAddSteps(2_000) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("today_debug_2000"),
            ) { Text(stringResource(R.string.today_debug_add_2000)) }
        }
    }
}
