package com.stopokhod.app.feature.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.stopokhod.app.core.designsystem.components.CollapsibleSectionCard
import com.stopokhod.app.core.designsystem.components.HelpSection
import com.stopokhod.app.core.designsystem.components.SectionDescription
import com.stopokhod.app.core.designsystem.components.SwitchRow
import com.stopokhod.app.core.designsystem.theme.Dimensions
import com.stopokhod.app.core.designsystem.theme.Spacing
import com.stopokhod.app.core.model.MapProvider
import com.stopokhod.app.core.model.RouteDetail

private const val CARTO_KEY_URL = "https://carto.com/basemaps/apikey/"
private const val GOOGLE_KEY_URL = "https://developers.google.com/maps/documentation/tile/get-api-key"
private const val MAX_API_KEY_LENGTH = 200

/** Collapsible "Map and route" section of the settings screen. */
@Composable
internal fun MapSettingsSection(
    state: SettingsUiState,
    onMapProviderSelect: (MapProvider) -> Unit,
    onRouteDetailSelect: (RouteDetail) -> Unit,
    onRouteCorrectionEnabledChange: (Boolean) -> Unit = {},
    onCartoApiKeyChange: (String) -> Unit = {},
    onGoogleApiKeyChange: (String) -> Unit = {},
) {
    CollapsibleSectionCard(
        title = stringResource(R.string.settings_section_map_route),
        testTag = "settings_map",
        initiallyExpanded = false,
        helpSections =
            listOf(
                HelpSection(
                    title = stringResource(R.string.settings_help_map_title),
                    body = stringResource(R.string.settings_help_map_body),
                ),
            ),
    ) {
        SectionDescription(
            text = stringResource(R.string.settings_map_desc),
            modifier = Modifier.testTag("settings_map_desc"),
        )
        Spacer(Modifier.height(Spacing.sm))
        MapProviderDropdown(selected = state.mapProvider, onSelect = onMapProviderSelect)
        if (state.mapProvider.requiresApiKey) {
            Spacer(Modifier.height(Spacing.sm))
            MapApiKeyField(
                provider = state.mapProvider,
                storedKey =
                    if (state.mapProvider == MapProvider.GOOGLE_MAPS) {
                        state.googleApiKey
                    } else {
                        state.cartoApiKey
                    },
                onSave = {
                    if (state.mapProvider == MapProvider.GOOGLE_MAPS) {
                        onGoogleApiKeyChange(it)
                    } else {
                        onCartoApiKeyChange(it)
                    }
                },
            )
        }
        Spacer(Modifier.height(Spacing.lg))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(Spacing.md))
        RouteSettingsSubsection(
            state = state,
            onRouteDetailSelect = onRouteDetailSelect,
            onRouteCorrectionEnabledChange = onRouteCorrectionEnabledChange,
        )
    }
}

@Composable
private fun RouteSettingsSubsection(
    state: SettingsUiState,
    onRouteDetailSelect: (RouteDetail) -> Unit,
    onRouteCorrectionEnabledChange: (Boolean) -> Unit,
) {
    Column(modifier = Modifier.testTag("settings_route")) {
        Text(
            text = stringResource(R.string.settings_section_route),
            style = MaterialTheme.typography.titleSmall,
        )
        Spacer(Modifier.height(Spacing.xs))
        SectionDescription(
            text = stringResource(R.string.settings_route_desc),
            modifier = Modifier.testTag("settings_route_desc"),
        )
        Spacer(Modifier.height(Spacing.sm))
        RouteDetail.entries.forEach { detail ->
            ChoiceRow(
                selected = state.routeDetail == detail,
                label = stringResource(detail.titleRes()),
                tag = "settings_route_${detail.name}",
                onClick = { onRouteDetailSelect(detail) },
            )
        }
    }
    Spacer(Modifier.height(Spacing.md))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Spacer(Modifier.height(Spacing.md))
    RouteCorrectionSwitch(
        checked = state.routeCorrectionEnabled,
        onCheckedChange = onRouteCorrectionEnabledChange,
    )
}

@Composable
private fun RouteCorrectionSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    SwitchRow(
        title = stringResource(R.string.settings_route_correction_title),
        description = stringResource(R.string.settings_route_correction_desc),
        checked = checked,
        onCheckedChange = onCheckedChange,
        testTag = "settings_route_correction",
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MapProviderDropdown(
    selected: MapProvider,
    onSelect: (MapProvider) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth().testTag("settings_map_dropdown"),
    ) {
        OutlinedTextField(
            value = stringResource(selected.titleRes()),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.settings_map_provider_label)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier =
                Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth()
                    .testTag("settings_map_dropdown_field"),
        )
        this.ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            MapProvider.entries.forEach { provider ->
                DropdownMenuItem(
                    text = { Text(stringResource(provider.titleRes())) },
                    onClick = {
                        expanded = false
                        onSelect(provider)
                    },
                    modifier = Modifier.testTag("settings_map_${provider.name}"),
                )
            }
        }
    }
}

@Composable
private fun MapApiKeyField(
    provider: MapProvider,
    storedKey: String,
    onSave: (String) -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val isGoogle = provider == MapProvider.GOOGLE_MAPS
    var draft by rememberSaveable(provider, storedKey) { mutableStateOf(storedKey) }
    val trimmed = draft.trim()
    Text(
        text = stringResource(R.string.settings_map_api_key_title),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.testTag("settings_map_api_key_title"),
    )
    Spacer(Modifier.height(Spacing.xs))
    SectionDescription(
        text =
            stringResource(
                if (isGoogle) {
                    R.string.settings_map_google_key_help
                } else {
                    R.string.settings_map_carto_key_help
                },
            ),
        modifier = Modifier.testTag("settings_map_api_key_help"),
    )
    Spacer(Modifier.height(Spacing.sm))
    OutlinedTextField(
        value = draft,
        onValueChange = { draft = it.take(MAX_API_KEY_LENGTH) },
        label = { Text(stringResource(R.string.settings_map_api_key_label)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("settings_map_api_key_input"),
    )
    if (storedKey.isBlank()) {
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = stringResource(R.string.settings_map_api_key_missing),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("settings_map_api_key_missing"),
        )
    }
    Spacer(Modifier.height(Spacing.sm))
    MapApiKeyActions(
        trimmed = trimmed,
        storedKey = storedKey,
        isGoogle = isGoogle,
        onSave = onSave,
        onOpenKeyPage = { uriHandler.openUri(if (isGoogle) GOOGLE_KEY_URL else CARTO_KEY_URL) },
    )
}

@Composable
private fun MapApiKeyActions(
    trimmed: String,
    storedKey: String,
    isGoogle: Boolean,
    onSave: (String) -> Unit,
    onOpenKeyPage: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { onSave(trimmed) },
            enabled = trimmed != storedKey,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimensions.touchTarget)
                    .testTag("settings_map_api_key_save"),
        ) {
            Text(stringResource(R.string.action_save), fontWeight = FontWeight.Normal)
        }
        TextButton(
            onClick = onOpenKeyPage,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimensions.touchTarget)
                    .testTag("settings_map_api_key_link"),
        ) {
            Text(stringResource(R.string.settings_map_get_key), fontWeight = FontWeight.Normal)
        }
    }
}

@Composable
private fun ChoiceRow(
    selected: Boolean,
    label: String,
    tag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = Dimensions.touchTarget)
                .clickable(onClick = onClick)
                .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(Spacing.sm))
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
    }
}

@StringRes
internal fun MapProvider.titleRes(): Int =
    when (this) {
        MapProvider.OPEN_STREET_MAP -> R.string.map_provider_osm
        MapProvider.OPEN_TOPO_MAP -> R.string.map_provider_opentopo
        MapProvider.CARTO_LIGHT -> R.string.map_provider_carto_light
        MapProvider.CARTO_DARK -> R.string.map_provider_carto_dark
        MapProvider.GOOGLE_MAPS -> R.string.map_provider_google
    }

@StringRes
internal fun RouteDetail.titleRes(): Int =
    when (this) {
        RouteDetail.ECONOMY -> R.string.route_detail_economy
        RouteDetail.NORMAL -> R.string.route_detail_normal
        RouteDetail.DETAILED -> R.string.route_detail_detailed
    }
