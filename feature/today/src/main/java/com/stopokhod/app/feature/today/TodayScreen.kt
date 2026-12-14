package com.stopokhod.app.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.core.designsystem.components.ProgressRing
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.components.StatTile
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.descriptionRes
import com.stopokhod.app.core.designsystem.formatDecimal
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.designsystem.titleRes
import com.stopokhod.app.core.designsystem.R as DesignR

@Composable
fun TodayScreen(
    onOpenSettings: () -> Unit,
    permissionGranted: Boolean = true,
    viewModel: TodayViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val locale = currentLocale()

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
    ) {
        ScreenHeader(title = stringResource(R.string.nav_today), onSettings = onOpenSettings)

        Spacer(Modifier.height(8.dp))

        ProgressRing(
            progress = state.progress,
            modifier =
                Modifier
                    .size(240.dp)
                    .align(Alignment.CenterHorizontally),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = formatInt(state.steps, locale),
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text =
                        pluralStringResource(
                            DesignR.plurals.today_goal_of,
                            state.goal.steps,
                            formatInt(state.goal.steps, locale),
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(DesignR.string.percent_value, state.percent),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatTile(
                value = stringResource(DesignR.string.unit_km, formatDecimal(state.distanceKm, locale)),
                label = stringResource(R.string.today_metric_distance),
                modifier = Modifier.weight(1f),
            )
            StatTile(
                value = stringResource(DesignR.string.unit_kcal, formatInt(state.caloriesKcal, locale)),
                label = stringResource(R.string.today_metric_calories),
                modifier = Modifier.weight(1f),
            )
        }

        if (!state.hasAnySource) {
            Spacer(Modifier.height(16.dp))
            SectionCard(modifier = Modifier) {
                Text(
                    text = stringResource(R.string.today_no_sensor),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        } else if (permissionGranted) {
            Spacer(Modifier.height(16.dp))
            SectionCard(title = stringResource(R.string.today_source_title)) {
                Text(
                    text = stringResource(state.source.titleRes()),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(state.source.descriptionRes()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (BuildConfig.DEBUG) {
            Spacer(Modifier.height(16.dp))
            SectionCard(title = stringResource(R.string.today_debug_title)) {
                Text(
                    text = stringResource(R.string.today_debug_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.debugAddSteps(500) },
                        modifier = Modifier.weight(1f),
                    ) { Text(stringResource(R.string.today_debug_add_500)) }
                    OutlinedButton(
                        onClick = { viewModel.debugAddSteps(2_000) },
                        modifier = Modifier.weight(1f),
                    ) { Text(stringResource(R.string.today_debug_add_2000)) }
                }
            }
        }
    }
}
