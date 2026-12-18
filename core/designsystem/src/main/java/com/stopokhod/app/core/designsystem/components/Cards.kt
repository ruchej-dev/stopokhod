package com.stopokhod.app.core.designsystem.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.stopokhod.app.core.designsystem.R
import com.stopokhod.app.core.designsystem.theme.Dimensions
import com.stopokhod.app.core.designsystem.theme.Spacing

/** Flat tonal section card with an optional title; no elevation so nested content stays calm. */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    helpBody: String? = null,
    helpSections: List<HelpSection> = emptyList(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val resolvedHelp = helpSections.ifEmpty { listOfNotNull(helpBody?.let { HelpSection(body = it) }) }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.padding(Dimensions.cardPadding)) {
            if (title != null || resolvedHelp.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (title != null) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (resolvedHelp.isNotEmpty()) {
                        BlockHelpButton(
                            title = title ?: stringResource(R.string.action_help),
                            sections = resolvedHelp,
                        )
                    }
                }
                Spacer(Modifier.height(Spacing.md))
            }
            content()
        }
    }
}

/** Flat tonal tile showing a value and its label; safe to nest inside [SectionCard]. */
@Composable
fun StatTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(Modifier.padding(Dimensions.cardPadding)) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Row showing a title and a value. */
@Composable
fun InfoRow(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = Spacing.xs + Spacing.xxs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(Spacing.sm))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
        )
    }
}

/** Row for long values: label on top, value below. */
@Composable
fun WideInfoRow(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Column(modifier = modifier.fillMaxWidth().padding(vertical = Spacing.xs + Spacing.xxs)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
        )
    }
}

/**
 * Clickable settings/action row with a title, optional description, leading icon and trailing
 * chevron. Used for data actions, profile navigation and similar list entries.
 */
@Composable
fun ActionRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    danger: Boolean = false,
    showChevron: Boolean = true,
    enabled: Boolean = true,
) {
    val contentColor =
        when {
            !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            danger -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurface
        }
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = Dimensions.touchTarget)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Box(Modifier.size(Dimensions.iconSize), contentAlignment = Alignment.Center) {
                leadingIcon()
            }
            Spacer(Modifier.width(Spacing.md))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = contentColor)
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Dimensions.iconSize),
            )
        }
    }
}

/**
 * Setting row with a switch. The whole row is the touch target and toggles the value
 * (accessibility: `Role.Switch`, 48 dp minimum).
 */
@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true,
    testTag: String? = null,
) {
    val tagged =
        if (testTag != null) modifier.testTag(testTag) else modifier
    Row(
        modifier =
            tagged
                .fillMaxWidth()
                .heightIn(min = Dimensions.touchTarget)
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = onCheckedChange,
                ).padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(Spacing.md))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            modifier = if (testTag != null) Modifier.testTag("${testTag}_toggle") else Modifier,
        )
    }
}

/** Screen header: optional back button on the left, optional actions on the right. */
@Suppress("LongMethod")
@Composable
fun ScreenHeader(
    title: String,
    onBack: (() -> Unit)? = null,
    onInfo: (() -> Unit)? = null,
    onInfoLongClick: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) trailing()
        if (onInfo != null) {
            val description = stringResource(R.string.action_info)
            if (onInfoLongClick != null) {
                InfoHeaderButton(
                    label = description,
                    longClickLabel = stringResource(R.string.action_open_debug),
                    onClick = onInfo,
                    onLongClick = onInfoLongClick,
                )
            } else {
                IconButton(onClick = onInfo) {
                    Icon(Icons.Filled.Info, contentDescription = description)
                }
            }
        }
        if (onSettings != null) {
            IconButton(onClick = onSettings) {
                Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.action_settings))
            }
        }
    }
}

/** Info action that also supports a hidden long press (opens the secret step debug screen). */
@Composable
private fun InfoHeaderButton(
    label: String,
    longClickLabel: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    Box(
        modifier =
            Modifier
                .size(Dimensions.touchTarget)
                .clip(CircleShape)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val releasedEarly =
                            withTimeoutOrNull(DEBUG_LONG_PRESS_TIMEOUT_MS) {
                                awaitReleaseOrCancel(down)
                            }
                        when (releasedEarly) {
                            true -> {
                                currentOnClick()
                            }

                            false -> {
                                Unit
                            }

                            null -> {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                currentOnLongClick()
                                consumeUntilRelease(down)
                            }
                        }
                    }
                }.semantics {
                    contentDescription = label
                    role = Role.Button
                    onClick(label = label) {
                        currentOnClick()
                        true
                    }
                    onLongClick(label = longClickLabel) {
                        currentOnLongClick()
                        true
                    }
                },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Info, contentDescription = null)
    }
}

/** Waits for a clean pointer release; `null` means the timeout expired while still held. */
private suspend fun AwaitPointerEventScope.awaitReleaseOrCancel(down: PointerInputChange): Boolean {
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == down.id } ?: return false
        if (event.changes.any { it.isConsumed }) return false
        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) return false
        if (!change.pressed) return true
    }
}

/** Swallows the rest of a long press so it cannot also trigger a click or a scroll. */
private suspend fun AwaitPointerEventScope.consumeUntilRelease(down: PointerInputChange) {
    var stillDown = true
    while (stillDown) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == down.id }
        stillDown = change?.pressed == true
        event.changes.forEach { it.consume() }
    }
}

/** Long press on Info is deliberately slow: the hidden debug screen must not open by accident. */
private const val DEBUG_LONG_PRESS_TIMEOUT_MS = 2_000L
