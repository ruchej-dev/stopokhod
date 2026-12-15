package com.stopokhod.app.feature.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.model.MapProvider
import com.stopokhod.app.core.model.RouteDetail

/** "Map" and "Route recording" sections of the settings screen. */
@Composable
internal fun MapSettingsSection(
    state: SettingsUiState,
    onMapProviderSelect: (MapProvider) -> Unit,
    onRouteDetailSelect: (RouteDetail) -> Unit,
) {
    SectionCard(
        title = stringResource(R.string.settings_section_map),
        modifier = Modifier.testTag("settings_map"),
    ) {
        Text(
            text = stringResource(R.string.settings_map_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        MapProvider.entries.forEach { provider ->
            ChoiceRow(
                selected = state.mapProvider == provider,
                label = stringResource(provider.titleRes()),
                tag = "settings_map_${provider.name}",
                onClick = { onMapProviderSelect(provider) },
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    SectionCard(
        title = stringResource(R.string.settings_section_route),
        modifier = Modifier.testTag("settings_route"),
    ) {
        Text(
            text = stringResource(R.string.settings_route_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    }

@StringRes
internal fun RouteDetail.titleRes(): Int =
    when (this) {
        RouteDetail.ECONOMY -> R.string.route_detail_economy
        RouteDetail.NORMAL -> R.string.route_detail_normal
        RouteDetail.DETAILED -> R.string.route_detail_detailed
    }
