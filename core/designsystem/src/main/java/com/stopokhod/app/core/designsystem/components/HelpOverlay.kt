package com.stopokhod.app.core.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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

/** Small "?" button for the top-right corner of a content block; opens [HelpOverlay]. */
@Composable
fun BlockHelpButton(
    title: String,
    sections: List<HelpSection>,
    modifier: Modifier = Modifier,
) {
    if (sections.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(false) }
    val label = stringResource(R.string.action_help)
    IconButton(
        onClick = { open = true },
        modifier =
            modifier
                .testTag("block_help")
                .semantics { contentDescription = label },
    ) {
        Text(
            text = "?",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
