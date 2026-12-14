package com.stopokhod.app.ui.screens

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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.BuildConfig
import com.stopokhod.app.R
import com.stopokhod.app.ui.StepsViewModel
import com.stopokhod.app.ui.components.ProgressRing
import com.stopokhod.app.ui.components.ScreenHeader
import com.stopokhod.app.ui.components.SectionCard
import com.stopokhod.app.ui.components.StatTile
import com.stopokhod.app.ui.currentLocale
import com.stopokhod.app.ui.formatDecimal
import com.stopokhod.app.ui.formatInt

/**
 * Rough energy estimate: walking burns about 0.5 kcal per kilogram of body weight per kilometre.
 * A deliberate approximation — the app has no height, age or sex data, so anything more precise
 * would be false precision (docs/AUDIT.md L4).
 */
private const val CALORIES_PER_KG_KM = 0.5f

@Composable
fun TodayScreen(
    viewModel: StepsViewModel,
    onOpenSettings: () -> Unit,
    permissionGranted: Boolean = true,
) {
    val steps by viewModel.todaySteps.collectAsStateWithLifecycle()
    val goal by viewModel.goal.collectAsStateWithLifecycle()
    val weight by viewModel.weight.collectAsStateWithLifecycle()
    val stepLength by viewModel.stepLength.collectAsStateWithLifecycle()
    val source by viewModel.activeSource.collectAsStateWithLifecycle()
    val locale = currentLocale()

    val distanceKm = steps * stepLength.centimeters / 100f / 1000f
    val calories = distanceKm * weight.kilograms * CALORIES_PER_KG_KM
    val progress = steps.toFloat() / goal.steps
    val capabilities = viewModel.capabilities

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
            progress = progress,
            modifier =
                Modifier
                    .size(240.dp)
                    .align(Alignment.CenterHorizontally),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = formatInt(steps, locale),
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = pluralStringResource(R.plurals.today_goal_of, goal.steps, formatInt(goal.steps, locale)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.percent_value, (progress * 100).toInt()),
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
                value = stringResource(R.string.unit_km, formatDecimal(distanceKm, locale)),
                label = stringResource(R.string.today_metric_distance),
                modifier = Modifier.weight(1f),
            )
            StatTile(
                value = stringResource(R.string.unit_kcal, formatInt(calories.toInt(), locale)),
                label = stringResource(R.string.today_metric_calories),
                modifier = Modifier.weight(1f),
            )
        }

        if (!capabilities.hasAnySource) {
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
                    text = stringResource(source.titleRes),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(source.descriptionRes),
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
