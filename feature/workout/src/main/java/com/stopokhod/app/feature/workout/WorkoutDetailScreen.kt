package com.stopokhod.app.feature.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
) {
    val locale = currentLocale()
    val summary = detail.summary
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("workout_detail"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            ScreenHeader(title = stringResource(R.string.workout_detail_title), onBack = onBack)
        }
        item(key = "date") {
            Text(
                text = formatShortDateTime(summary.startedAtEpochMs, locale),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        item(key = "summary") {
            DetailSummaryCard(summary = summary, locale = locale)
        }
        if (summary.hasRoute) {
            item(key = "route") {
                OutlinedButton(
                    onClick = { onOpenRoute(detail.id) },
                    modifier = Modifier.fillMaxWidth().testTag("workout_show_route_button"),
                ) {
                    Text(stringResource(R.string.workout_route_button))
                }
            }
        }
        item(key = "chart") {
            SectionCard(title = stringResource(R.string.workout_chart_title)) {
                WorkoutChart(detail.chart)
            }
        }
        if (detail.laps.isNotEmpty()) {
            item(key = "laps") { LapsCard(laps = detail.laps) }
        }
    }
}

@Composable
private fun DetailSummaryCard(
    summary: WorkoutSummaryUi,
    locale: Locale,
) {
    SectionCard(modifier = Modifier.testTag("workout_detail_summary")) {
        DetailMetaRows(summary = summary, locale = locale)
        DetailResultRows(summary = summary, locale = locale)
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
    InfoRow(
        title = stringResource(R.string.workout_metric_avg_speed),
        value = stringResource(R.string.workout_unit_kmh, formatDecimal(summary.averageSpeedKmh, locale)),
    )
    InfoRow(
        title = stringResource(R.string.workout_metric_max_speed),
        value = stringResource(R.string.workout_unit_kmh, formatDecimal(summary.maxSpeedKmh, locale)),
    )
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
