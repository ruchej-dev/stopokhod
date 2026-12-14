package com.stopokhod.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.stopokhod.app.ui.DayStat
import com.stopokhod.app.ui.currentLocale
import com.stopokhod.app.ui.formatWeekdayShort

@Composable
fun WeeklyChart(
    data: List<DayStat>,
    goal: Int,
    modifier: Modifier = Modifier,
) {
    val maxValue = maxOf(data.maxOfOrNull { it.steps } ?: 0, goal).coerceAtLeast(1)
    val locale = currentLocale()

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(150.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        data.forEach { day ->
            val fraction =
                if (day.steps <= 0) {
                    0f
                } else {
                    (day.steps.toFloat() / maxValue).coerceIn(0.05f, 1f)
                }

            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    if (fraction > 0f) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth(0.55f)
                                    .fillMaxHeight(fraction)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (day.isToday) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.32f)
                                        },
                                    ),
                        )
                    }
                }
                Text(
                    text = formatWeekdayShort(day.date, locale),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
                    color =
                        if (day.isToday) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}
