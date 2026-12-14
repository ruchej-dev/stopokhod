package com.stopokhod.app.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.stopokhod.app.R
import com.stopokhod.app.core.designsystem.components.SectionCard

/**
 * Explains that tracking is off and offers the only two possible actions:
 * ask for the permission again, or open the app settings after a permanent denial.
 */
@Composable
fun PermissionCard(
    canRequest: Boolean,
    onGrant: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(
        modifier = modifier.padding(horizontal = 20.dp, vertical = 8.dp).testTag("permission_card"),
        title = stringResource(R.string.permission_title),
    ) {
        Text(
            text = stringResource(R.string.permission_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = if (canRequest) onGrant else onOpenSettings,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("permission_action"),
        ) {
            Text(
                stringResource(
                    if (canRequest) R.string.permission_grant else R.string.permission_open_settings,
                ),
            )
        }
    }
}
