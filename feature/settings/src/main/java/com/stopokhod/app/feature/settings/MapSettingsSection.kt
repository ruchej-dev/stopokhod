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
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.components.SectionDescription
import com.stopokhod.app.core.model.MapProvider
import com.stopokhod.app.core.model.RouteDetail

private const val CARTO_KEY_URL = "https://carto.com/basemaps/apikey/"
private const val GOOGLE_KEY_URL = "https://developers.google.com/maps/documentation/tile/get-api-key"
private const val MAX_API_KEY_LENGTH = 200

/** "Map" and "Route recording" sections of the settings screen. */
@Composable
internal fun MapSettingsSection(
    state: SettingsUiState,
    onMapProviderSelect: (MapProvider) -> Unit,
    onRouteDetailSelect: (RouteDetail) -> Unit,
    onCartoApiKeyChange: (String) -> Unit = {},
    onGoogleApiKeyChange: (String) -> Unit = {},
) {
    SectionCard(
        title = stringResource(R.string.settings_section_map),
        modifier = Modifier.testTag("settings_map"),
    ) {
        SectionDescription(
            text = stringResource(R.string.settings_map_desc),
            modifier = Modifier.testTag("settings_map_desc"),
        )
        Spacer(Modifier.height(8.dp))
        MapProviderDropdown(selected = state.mapProvider, onSelect = onMapProviderSelect)
        if (state.mapProvider.requiresApiKey) {
            Spacer(Modifier.height(8.dp))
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
    }
    Spacer(Modifier.height(12.dp))
    SectionCard(
        title = stringResource(R.string.settings_section_route),
        modifier = Modifier.testTag("settings_route"),
    ) {
        SectionDescription(
            text = stringResource(R.string.settings_route_desc),
            modifier = Modifier.testTag("settings_route_desc"),
        )
        Spacer(Modifier.height(8.dp))
        RouteDetail.entries.forEach { detail ->
            ChoiceRow(
                selected = state.routeDetail == detail,
                label = stringResource(detail.titleRes()),
                tag = "settings_route_${detail.name}",
                onClick = { onRouteDetailSelect(detail) },
            )
        }
    }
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
    Spacer(Modifier.height(4.dp))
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
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = draft,
        onValueChange = { draft = it.take(MAX_API_KEY_LENGTH) },
        label = { Text(stringResource(R.string.settings_map_api_key_label)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("settings_map_api_key_input"),
    )
    if (storedKey.isBlank()) {
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.settings_map_api_key_missing),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("settings_map_api_key_missing"),
        )
    }
    Spacer(Modifier.height(8.dp))
    Column(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { onSave(trimmed) },
            enabled = trimmed != storedKey,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_map_api_key_save"),
        ) {
            Text(stringResource(R.string.action_save), fontWeight = FontWeight.Normal)
        }
        TextButton(
            onClick = { uriHandler.openUri(if (isGoogle) GOOGLE_KEY_URL else CARTO_KEY_URL) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_map_api_key_link"),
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
                .heightIn(min = 48.dp)
                .clickable(onClick = onClick)
                .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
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
