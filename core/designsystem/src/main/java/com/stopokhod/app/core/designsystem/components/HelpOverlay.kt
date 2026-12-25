package com.stopokhod.app.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.stopokhod.app.core.designsystem.R
import com.stopokhod.app.core.designsystem.theme.Dimensions
import com.stopokhod.app.core.designsystem.theme.Spacing

/** One titled block of an in-screen help page. */
data class HelpSection(
    val title: String? = null,
    val body: String,
)

/**
 * Full-screen help page shown above the current screen. The underlying screen keeps its state
 * and the back arrow returns to it without navigation.
 */
@Composable
fun HelpOverlay(
    title: String,
    sections: List<HelpSection>,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize().testTag("help_overlay"),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = Dimensions.screenHorizontal)
                        .padding(top = Spacing.sm, bottom = Spacing.xxl),
            ) {
                ScreenHeader(title = title, onBack = onDismiss)
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    sections.forEach { section ->
                        SectionCard(title = section.title) {
                            Text(
                                text = section.body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Quiet tonal help button for the top-right corner of a content block; opens [HelpOverlay].
 * The visible circle stays small (32 dp) while the touch target keeps the required 48 dp.
 */
@Composable
fun BlockHelpButton(
    title: String,
    sections: List<HelpSection>,
    modifier: Modifier = Modifier,
) {
    if (sections.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(false) }
    val label = stringResource(R.string.action_help)
    Box(
        modifier =
            modifier
                .minimumInteractiveComponentSize()
                .size(HELP_BUTTON_SIZE)
                .testTag("block_help")
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(role = Role.Button, onClick = { open = true })
                .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_help_outline),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(HELP_ICON_SIZE),
        )
    }
    if (open) {
        HelpOverlay(
            title = title,
            sections = sections,
            onDismiss = { open = false },
        )
    }
}

private val HELP_BUTTON_SIZE = 32.dp
private val HELP_ICON_SIZE = 18.dp
