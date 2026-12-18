package com.stopokhod.app.feature.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.core.data.health.HealthConnectPermissions
import com.stopokhod.app.core.data.health.HealthConnectStatus
import com.stopokhod.app.core.designsystem.components.ActionRow
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.components.SectionDescription
import com.stopokhod.app.core.designsystem.components.SwitchRow
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.designsystem.theme.Dimensions
import com.stopokhod.app.core.designsystem.theme.Spacing
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme

@Composable
fun HealthConnectRoute(
    onBack: () -> Unit,
    viewModel: HealthConnectViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val launcher =
        rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
            viewModel.onPermissionsResult(granted.containsAll(HealthConnectPermissions.REQUIRED))
        }
    HealthConnectScreen(
        state = state,
        onBack = onBack,
        onEnable = { launcher.launch(HealthConnectPermissions.REQUIRED) },
        onDisable = viewModel::disable,
        onImport = viewModel::importSteps,
        onExport = viewModel::exportSteps,
        onOpenSettings = {
            try {
                context.startActivity(Intent(HEALTH_HOME_SETTINGS_ACTION))
            } catch (e: ActivityNotFoundException) {
                android.util.Log.w("HealthConnectScreen", "No Health Connect settings activity", e)
            }
        },
    )
}

private const val HEALTH_HOME_SETTINGS_ACTION = "android.health.connect.action.HEALTH_HOME_SETTINGS"

@Composable
fun HealthConnectScreen(
    state: HealthConnectUiState,
    onBack: () -> Unit,
    onEnable: () -> Unit = {},
    onDisable: () -> Unit = {},
    onImport: () -> Unit = {},
    onExport: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .testTag("health_connect_screen")
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimensions.screenHorizontal)
                .padding(bottom = Spacing.xxl),
    ) {
        ScreenHeader(
            title = stringResource(R.string.hc_title),
            onBack = onBack,
        )
        Spacer(Modifier.height(Spacing.sm))
        SectionCard(modifier = Modifier.testTag("hc_intro")) {
            SectionDescription(text = stringResource(R.string.hc_intro))
            Spacer(Modifier.height(Spacing.sm))
            SectionDescription(text = stringResource(R.string.hc_privacy))
            Spacer(Modifier.height(Spacing.md))
            OutlinedButton(
                onClick = onOpenSettings,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("hc_open_settings"),
            ) {
                Text(stringResource(R.string.hc_open_settings))
            }
        }
        HealthConnectStatusMessage(state = state)
        Spacer(Modifier.height(Spacing.md))
        HealthConnectActions(
            state = state,
            onEnable = onEnable,
            onDisable = onDisable,
            onImport = onImport,
            onExport = onExport,
        )
        HealthConnectMessageText(state = state)
        if (state.permissionsGranted && !state.enabled) {
            Spacer(Modifier.height(Spacing.md))
            Text(
                text = stringResource(R.string.hc_permission_kept),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("hc_permission_kept"),
            )
        }
    }
}

@Composable
private fun HealthConnectStatusMessage(state: HealthConnectUiState) {
    if (!state.loaded || state.status == HealthConnectStatus.AVAILABLE) return
    Spacer(Modifier.height(Spacing.md))
    Text(
        text =
            stringResource(
                if (state.status == HealthConnectStatus.UPDATE_REQUIRED) {
                    R.string.hc_status_update_required
                } else {
                    R.string.hc_status_unavailable
                },
            ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.testTag("hc_status"),
    )
}

@Composable
private fun HealthConnectActions(
    state: HealthConnectUiState,
    onEnable: () -> Unit,
    onDisable: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
) {
    val available = state.loaded && state.status == HealthConnectStatus.AVAILABLE
    val synced = state.enabled && state.permissionsGranted
    SectionCard(
        title = stringResource(R.string.hc_actions_title),
        modifier = Modifier.testTag("hc_actions"),
    ) {
        SwitchRow(
            title = stringResource(R.string.hc_sync_switch),
            checked = synced,
            enabled = !state.busy && available,
            onCheckedChange = { checked ->
                if (checked) onEnable() else onDisable()
            },
            testTag = "hc_sync",
        )
        if (synced) {
            Spacer(Modifier.height(Spacing.sm))
            ActionRow(
                title = stringResource(R.string.hc_import),
                onClick = onImport,
                showChevron = false,
                enabled = !state.busy,
                modifier = Modifier.testTag("hc_import"),
            )
            ActionRow(
                title = stringResource(R.string.hc_export),
                onClick = onExport,
                showChevron = false,
                enabled = !state.busy,
                modifier = Modifier.testTag("hc_export"),
            )
        }
    }
}

@Composable
private fun HealthConnectMessageText(state: HealthConnectUiState) {
    val message = state.message ?: return
    val failed = message is HealthConnectMessage.Failed
    val container =
        if (failed) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val content =
        if (failed) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Spacer(Modifier.height(Spacing.md))
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("hc_message"),
        shape = MaterialTheme.shapes.medium,
        color = container,
    ) {
        Text(
            text = messageText(message),
            style = MaterialTheme.typography.bodyMedium,
            color = content,
            modifier = Modifier.padding(Spacing.md),
        )
    }
}

@Composable
private fun messageText(message: HealthConnectMessage): String {
    val locale = currentLocale()
    return when (message) {
        HealthConnectMessage.PermissionDenied -> {
            stringResource(R.string.hc_permission_denied)
        }

        HealthConnectMessage.Disabled -> {
            stringResource(R.string.hc_disabled)
        }

        is HealthConnectMessage.Imported -> {
            stringResource(
                R.string.hc_imported,
                message.days,
                formatInt(message.steps, locale),
            )
        }

        is HealthConnectMessage.Exported -> {
            stringResource(R.string.hc_exported, message.days)
        }

        HealthConnectMessage.Failed -> {
            stringResource(R.string.hc_failed)
        }
    }
}

/** States for previews: available/disabled, enabled, and provider missing (docs/AUDIT.md B11). */
class HealthConnectStateProvider : PreviewParameterProvider<HealthConnectUiState> {
    override val values =
        sequenceOf(
            HealthConnectUiState(
                loaded = true,
                status = HealthConnectStatus.AVAILABLE,
                enabled = false,
                permissionsGranted = false,
            ),
            HealthConnectUiState(
                loaded = true,
                status = HealthConnectStatus.AVAILABLE,
                enabled = true,
                permissionsGranted = true,
                message = HealthConnectMessage.Imported(days = 3, steps = 12_500),
            ),
            HealthConnectUiState(
                loaded = true,
                status = HealthConnectStatus.NOT_SUPPORTED,
            ),
        )
}

@Preview(name = "Health Connect · light", showBackground = true, widthDp = 360, heightDp = 800)
@Preview(
    name = "Health Connect · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 800,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Preview(name = "Health Connect · ru", showBackground = true, widthDp = 360, heightDp = 800, locale = "ru")
@Composable
private fun HealthConnectScreenPreview(
    @PreviewParameter(HealthConnectStateProvider::class) state: HealthConnectUiState,
) {
    StopokhodTheme {
        HealthConnectScreen(state = state, onBack = {})
    }
}
