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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.BuildConfig
import com.stopokhod.app.ui.StepsViewModel
import com.stopokhod.app.ui.components.ProgressRing
import com.stopokhod.app.ui.components.ScreenHeader
import com.stopokhod.app.ui.components.SectionCard
import com.stopokhod.app.ui.components.StatTile
import com.stopokhod.app.ui.formatDecimal
import com.stopokhod.app.ui.formatInt

@Composable
fun TodayScreen(
    viewModel: StepsViewModel,
    onOpenSettings: () -> Unit,
) {
    val steps by viewModel.todaySteps.collectAsStateWithLifecycle()
    val goal by viewModel.goal.collectAsStateWithLifecycle()
    val weight by viewModel.weightKg.collectAsStateWithLifecycle()
    val stepLength by viewModel.stepLengthCm.collectAsStateWithLifecycle()
    val source by viewModel.activeSource.collectAsStateWithLifecycle()

    val distanceKm = steps * stepLength / 100f / 1000f
    val calories = distanceKm * weight * 0.5f
    val progress = if (goal > 0) steps.toFloat() / goal else 0f
    val capabilities = viewModel.capabilities

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
    ) {
        ScreenHeader(title = "Сегодня", onSettings = onOpenSettings)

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
                    text = formatInt(steps),
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "из ${formatInt(goal)} шагов",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${(progress * 100).toInt()}%",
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
                value = "${formatDecimal(distanceKm)} км",
                label = "Дистанция",
                modifier = Modifier.weight(1f),
            )
            StatTile(
                value = "${formatInt(calories.toInt())} ккал",
                label = "Сожжено",
                modifier = Modifier.weight(1f),
            )
        }

        if (!capabilities.hasAnySource) {
            Spacer(Modifier.height(16.dp))
            SectionCard(modifier = Modifier) {
                Text(
                    text =
                        "На этом телефоне нет ни счётчика шагов, ни детектора, ни акселерометра — " +
                            "считать шаги нечем.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        } else {
            Spacer(Modifier.height(16.dp))
            SectionCard(title = "Откуда берутся шаги") {
                Text(
                    text = source.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = source.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (BuildConfig.DEBUG) {
            Spacer(Modifier.height(16.dp))
            SectionCard(title = "Демо-режим (только debug)") {
                Text(
                    text =
                        "На эмуляторе нет датчика шагов — добавьте шаги вручную. " +
                            "Они пройдут тот же путь, что и настоящие.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.debugAddSteps(500) },
                        modifier = Modifier.weight(1f),
                    ) { Text("+500") }
                    OutlinedButton(
                        onClick = { viewModel.debugAddSteps(2_000) },
                        modifier = Modifier.weight(1f),
                    ) { Text("+2 000") }
                }
            }
        }
    }
}
