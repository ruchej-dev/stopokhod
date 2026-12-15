package com.stopokhod.app.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.stopokhod.app.core.data.settings.NumberSetting

/**
 * Slider with a label and the current value. The value is saved when the finger is lifted, not on
 * every frame.
 *
 * Range and step come from [NumberSetting], so the screen cannot offer values the repository
 * rejects (docs/AUDIT.md L3, L4).
 */
@Composable
fun SettingSlider(
    title: String,
    value: Float,
    spec: NumberSetting,
    format: (Float) -> String,
    onValueChange: (Float) -> Unit,
    description: String? = null,
    testTag: String? = null,
) {
    var local by remember { mutableFloatStateOf(value) }
    LaunchedEffect(value) { local = value }
    val formatted = format(local)

    Column(Modifier.fillMaxWidth().let { if (testTag != null) it.testTag(testTag) else it }) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = formatted,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        Slider(
            value = local.coerceIn(spec.range.start, spec.range.endInclusive),
            onValueChange = { local = it },
            onValueChangeFinished = { onValueChange(local) },
            valueRange = spec.range,
            steps = spec.sliderSteps,
            modifier =
                Modifier
                    .semantics { stateDescription = formatted }
                    .let { if (testTag != null) it.testTag("${testTag}_slider") else it },
        )
        if (description != null) {
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
