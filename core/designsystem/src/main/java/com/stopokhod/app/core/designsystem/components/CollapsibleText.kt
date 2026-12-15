package com.stopokhod.app.core.designsystem.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stopokhod.app.core.designsystem.R

/**
 * Long explanatory text that collapses to [collapsedMaxLines] and expands on demand, so help
 * and settings screens stay scannable at 100% and 200% font scale. The toggle only appears when
 * the text actually overflows.
 */
@Composable
fun CollapsibleText(
    text: String,
    modifier: Modifier = Modifier,
    collapsedMaxLines: Int = DEFAULT_COLLAPSED_LINES,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    testTag: String? = null,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var overflowing by remember { mutableStateOf(false) }
    Column(modifier = modifier.animateContentSize()) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = color,
            maxLines = if (expanded) Int.MAX_VALUE else collapsedMaxLines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { result ->
                if (!expanded) {
                    overflowing = result.lineCount > collapsedMaxLines || result.hasVisualOverflow
                }
            },
            modifier =
                if (testTag != null) {
                    Modifier.fillMaxWidth().testTag(testTag)
                } else {
                    Modifier.fillMaxWidth()
                },
        )
        if (overflowing || expanded) {
            val tagSuffix = testTag?.let { "${it}_toggle" } ?: "collapsible_toggle"
            TextButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.heightIn(min = 48.dp).testTag(tagSuffix),
            ) {
                Text(
                    text =
                        stringResource(
                            if (expanded) R.string.action_show_less else R.string.action_show_more,
                        ),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

private const val DEFAULT_COLLAPSED_LINES = 3
