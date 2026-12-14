package com.stopokhod.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stopokhod.app.ui.StepsViewModel
import com.stopokhod.app.ui.components.InfoRow
import com.stopokhod.app.ui.components.ScreenHeader
import com.stopokhod.app.ui.components.SectionCard
import com.stopokhod.app.ui.components.WideInfoRow
import com.stopokhod.app.ui.formatDecimal
import com.stopokhod.app.ui.formatInt

@Composable
fun ProfileScreen(
    viewModel: StepsViewModel,
    onOpenSettings: () -> Unit,
) {
    val goal by viewModel.goal.collectAsStateWithLifecycle()
    val weight by viewModel.weightKg.collectAsStateWithLifecycle()
    val stepLength by viewModel.stepLengthCm.collectAsStateWithLifecycle()
    val sensitivity by viewModel.sensitivity.collectAsStateWithLifecycle()
    val source by viewModel.activeSource.collectAsStateWithLifecycle()

    val capabilities = viewModel.capabilities
    val yes = MaterialTheme.colorScheme.secondary
    val no = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
    ) {
        ScreenHeader(title = "Профиль", onSettings = onOpenSettings)

        Spacer(Modifier.height(8.dp))

        SectionCard(title = "Мои параметры") {
            InfoRow("Цель в день", "${formatInt(goal)} шагов")
            InfoRow("Вес", "${formatDecimal(weight, 0)} кг")
            InfoRow("Длина шага", "${formatDecimal(stepLength, 0)} см")
            InfoRow("Чувствительность", "$sensitivity из 100")
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Изменить") }
        }

        Spacer(Modifier.height(16.dp))

        SectionCard(title = "Возможности телефона") {
            WideInfoRow("Источник шагов", source.title, yes)
            CapabilityRow("Счётчик шагов", capabilities.hasStepCounter, yes, no)
            CapabilityRow("Детектор шагов", capabilities.hasStepDetector, yes, no)
            CapabilityRow("Акселерометр", capabilities.hasAccelerometer, yes, no)
            CapabilityRow("Датчик значимых движений", capabilities.hasSignificantMotion, yes, no)
            CapabilityRow("Гироскоп", capabilities.hasGyroscope, yes, no)
            CapabilityRow("Пульсометр", capabilities.hasHeartRate, yes, no)

            capabilities.stepSensorName?.let { name ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Шаговый датчик: $name (${capabilities.stepSensorVendor ?: "—"})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        SectionCard(title = "Как это работает") {
            Text(
                text = source.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text =
                    "Датчики «значимые движения», гироскоп и пульсометр приложение определяет, " +
                        "но пока не использует — они показаны для совместимости с будущими версиями.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CapabilityRow(
    title: String,
    available: Boolean,
    yes: Color,
    no: Color,
) {
    InfoRow(
        title = title,
        value = if (available) "есть" else "нет",
        valueColor = if (available) yes else no,
    )
}
