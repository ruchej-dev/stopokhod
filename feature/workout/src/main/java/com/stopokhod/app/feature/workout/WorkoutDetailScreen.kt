package com.stopokhod.app.feature.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.stopokhod.app.core.designsystem.components.InfoRow
import com.stopokhod.app.core.designsystem.components.ScreenHeader
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.currentLocale
import com.stopokhod.app.core.designsystem.formatDecimal
import com.stopokhod.app.core.designsystem.formatDuration
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.designsystem.formatShortDateTime
import com.stopokhod.app.core.designsystem.titleRes
import com.stopokhod.app.core.model.WorkoutKind
import java.util.Locale
import com.stopokhod.app.core.designsystem.R as DesignR

/** Saved workout: summary numbers, distance/speed chart and the lap list. */
@Composable
fun WorkoutDetailScreen(
    detail: WorkoutDetailUi,
    onBack: () -> Unit,
    onOpenRoute: (Long) -> Unit = {},
    onDelete: () -> Unit = {},
    deleteFailed: Boolean = false,
) {
    val locale = currentLocale()
    val summary = detail.summary
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var speedUnit by rememberSaveable { mutableStateOf(SpeedUnit.KMH) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("workout_detail"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            ScreenHeader(title = stringResource(R.string.workout_detail_title), onBack = onBack)
        }
        if (deleteFailed) {
            item(key = "delete_error") { DeleteWorkoutError() }
        }
        item(key = "speed_unit") { SpeedUnitToggle(speedUnit = speedUnit, onSelect = { speedUnit = it }) }
        item(key = "date") {
            Text(
                text = formatShortDateTime(summary.startedAtEpochMs, locale),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        item(key = "summary") {
            DetailSummaryCard(summary = summary, locale = locale, speedUnit = speedUnit)
        }
        if (summary.hasRoute) {
            item(key = "route") { ShowRouteButton(onClick = { onOpenRoute(detail.id) }) }
        }
        item(key = "chart") {
            SectionCard(title = stringResource(R.string.workout_chart_title)) {
                WorkoutChart(detail.chart, speedUnit = speedUnit)
            }
        }
        if (detail.laps.isNotEmpty()) {
            item(key = "laps") { LapsCard(laps = detail.laps, speedUnit = speedUnit) }
        }
        item(key = "delete") {
            DeleteWorkoutButton(onClick = { confirmDelete = true })
        }
    }
    if (confirmDelete) {
        DeleteWorkoutDialog(
            confirmTag = "workout_detail_delete_confirm",
            cancelTag = "workout_detail_delete_cancel",
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun DeleteWorkoutError() {
    Text(
        text = stringResource(R.string.workout_delete_error),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(horizontal = 4.dp).testTag("workout_delete_error"),
    )
}

@Composable
private fun DeleteWorkoutButton(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        modifier = Modifier.fillMaxWidth().testTag("workout_detail_delete"),
    ) {
        Text(stringResource(R.string.workout_delete_action))
    }
}

@Composable
private fun SpeedUnitToggle(
    speedUnit: SpeedUnit,
    onSelect: (SpeedUnit) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = speedUnit == SpeedUnit.KMH,
            onClick = { onSelect(SpeedUnit.KMH) },
            label = { Text(stringResource(R.string.workout_speed_unit_kmh)) },
            modifier = Modifier.testTag("workout_speed_unit_kmh"),
        )
        FilterChip(
            selected = speedUnit == SpeedUnit.SPM,
            onClick = { onSelect(SpeedUnit.SPM) },
            label = { Text(stringResource(R.string.workout_speed_unit_spm)) },
            modifier = Modifier.testTag("workout_speed_unit_spm"),
        )
    }
}

@Composable
private fun DetailSummaryCard(
    summary: WorkoutSummaryUi,
    locale: Locale,
    speedUnit: SpeedUnit,
) {
    SectionCard(modifier = Modifier.testTag("workout_detail_summary")) {
        DetailMetaRows(summary = summary, locale = locale)
        DetailResultRows(summary = summary, locale = locale, speedUnit = speedUnit)
    }
}

@Composable
private fun DetailMetaRows(
    summary: WorkoutSummaryUi,
    locale: Locale,
) {
    InfoRow(
        title = stringResource(R.string.workout_kind_title),
        value =
            if (summary.kind == WorkoutKind.LAPS && summary.lapLengthMeters != null) {
                stringResource(
                    R.string.workout_mode_laps,
                    formatDecimal(summary.lapLengthMeters, locale, decimals = 0),
                )
            } else {
                stringResource(R.string.workout_mode_free)
            },
    )
    if (summary.kind == WorkoutKind.LAPS && summary.lapLengthMeters != null) {
        InfoRow(
            title = stringResource(R.string.workout_lap_length_label),
            value =
                stringResource(
                    R.string.workout_unit_m,
                    formatDecimal(summary.lapLengthMeters, locale, decimals = 0),
                ),
        )
    }
    InfoRow(
        title = stringResource(R.string.workout_metric_duration),
        value = formatDuration(summary.durationMs),
    )
    InfoRow(
        title = stringResource(R.string.workout_metric_steps),
        value =
            pluralStringResource(
                DesignR.plurals.steps_count,
                summary.steps,
                formatInt(summary.steps, locale),
            ),
    )
}

@Composable
private fun SpeedInfoRows(
    summary: WorkoutSummaryUi,
    locale: Locale,
    speedUnit: SpeedUnit,
) {
    InfoRow(
        title = stringResource(R.string.workout_metric_avg_speed),
        value =
            speedValue(
                speedKmh = summary.averageSpeedKmh,
                cadenceSpm = summary.averageCadenceSpm,
                speedUnit = speedUnit,
                locale = locale,
            ),
    )
    InfoRow(
        title = stringResource(R.string.workout_metric_max_speed),
        value =
            speedValue(
                speedKmh = summary.maxSpeedKmh,
                cadenceSpm = summary.maxCadenceSpm,
                speedUnit = speedUnit,
                locale = locale,
            ),
    )
}

@Composable
private fun ShowRouteButton(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag("workout_show_route_button"),
    ) {
        Text(stringResource(R.string.workout_route_button))
    }
}

@Composable
private fun speedValue(
    speedKmh: Float,
    cadenceSpm: Int,
    speedUnit: SpeedUnit,
    locale: Locale,
): String =
    when (speedUnit) {
        SpeedUnit.KMH -> stringResource(R.string.workout_unit_kmh, formatDecimal(speedKmh, locale))
        SpeedUnit.SPM -> stringResource(R.string.workout_unit_spm, formatInt(cadenceSpm, locale))
    }

@Composable
private fun distanceSourceText(summary: WorkoutSummaryUi): String =
    when {
        summary.kind == WorkoutKind.LAPS -> stringResource(R.string.workout_distance_laps)
        summary.usesGpsDistance -> stringResource(R.string.workout_distance_gps)
        else -> stringResource(R.string.workout_distance_steps)
    }

@Composable
private fun DetailResultRows(
    summary: WorkoutSummaryUi,
    locale: Locale,
    speedUnit: SpeedUnit,
) {
    InfoRow(
        title = stringResource(R.string.workout_metric_distance),
        value = stringResource(DesignR.string.unit_km, formatDecimal(summary.distanceKm, locale)),
    )
    InfoRow(
        title = stringResource(R.string.workout_distance_source),
        value = distanceSourceText(summary),
    )
    if (summary.hasRoute) {
        InfoRow(
            title = stringResource(R.string.workout_metric_route),
            value = stringResource(DesignR.string.unit_km, formatDecimal(summary.routeLengthKm, locale)),
        )
    }
    SpeedInfoRows(summary = summary, locale = locale, speedUnit = speedUnit)
    if (summary.lapsCount > 0 || summary.goalLaps != null) {
        val completedLaps =
            pluralStringResource(
                R.plurals.workout_laps_count,
                summary.lapsCount,
                formatInt(summary.lapsCount, locale),
            )
        InfoRow(
            title = stringResource(R.string.workout_metric_laps),
            value =
                if (summary.goalLaps != null) {
                    stringResource(
                        R.string.workout_laps_progress,
                        completedLaps,
                        pluralStringResource(
                            R.plurals.workout_laps_count,
                            summary.goalLaps,
                            formatInt(summary.goalLaps, locale),
                        ),
                    )
                } else {
                    completedLaps
                },
        )
    }
    summary.source?.let { source ->
        InfoRow(
            title = stringResource(R.string.workout_source_title),
            value = stringResource(source.titleRes()),
        )
    }
}
