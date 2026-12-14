package com.stopokhod.app.widget

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.material3.ColorProviders
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.stopokhod.app.R
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.designsystem.formatInt
import com.stopokhod.app.core.designsystem.theme.StopokhodDarkColors
import com.stopokhod.app.core.designsystem.theme.StopokhodLightColors
import com.stopokhod.app.ui.MainActivity
import dagger.hilt.EntryPoints

/** Home-screen widget: today's steps, goal and a progress ring; a tap opens the app. */
class StepsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val entryPoint = EntryPoints.get(context.applicationContext, StepsWidgetEntryPoint::class.java)
        val settings: SettingsRepository = entryPoint.settingsRepository()
        val data =
            StepsWidgetData.from(
                steps =
                    entryPoint
                        .stepRepository()
                        .today.value.steps,
                goal = settings.goal.value,
                weight = settings.weight.value,
                stepLength = settings.stepLength.value,
            )
        val locale = context.resources.configuration.locales[0]
        val night =
            context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                Configuration.UI_MODE_NIGHT_YES
        val scheme = if (night) StopokhodDarkColors else StopokhodLightColors
        val ring =
            ImageProvider(
                WidgetRingBitmap.create(
                    context = context,
                    progress = data.progress,
                    primary = scheme.primary,
                    track = scheme.surfaceVariant,
                ),
            )

        val stepsText = formatInt(data.steps, locale)
        val goalText = context.getString(R.string.widget_goal, formatInt(data.goalSteps, locale))
        val percentText =
            context.getString(com.stopokhod.app.core.designsystem.R.string.percent_value, data.percent)
        val description =
            context.getString(R.string.widget_a11y, stepsText, data.percent, formatInt(data.goalSteps, locale))
        provideContent {
            WidgetContent(
                ring = ring,
                stepsText = stepsText,
                goalText = goalText,
                percentText = percentText,
                description = description,
            )
        }
    }
}

@Composable
private fun WidgetContent(
    ring: ImageProvider,
    stepsText: String,
    goalText: String,
    percentText: String,
    description: String,
) {
    GlanceTheme(colors = ColorProviders(light = StopokhodLightColors, dark = StopokhodDarkColors)) {
        val rootModifier =
            GlanceModifier
                .fillMaxSize()
                .appWidgetBackground()
                .background(GlanceTheme.colors.surface)
                .cornerRadius(24.dp)
                .padding(10.dp)
                .clickable(actionStartActivity<MainActivity>())
                .semantics { contentDescription = description }
        Box(modifier = rootModifier, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(modifier = GlanceModifier.size(WidgetRingBitmap.RING_DP.dp), contentAlignment = Alignment.Center) {
                    Image(provider = ring, contentDescription = null, modifier = GlanceModifier.fillMaxSize())
                    Text(
                        text = percentText,
                        style =
                            TextStyle(
                                color = GlanceTheme.colors.primary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        maxLines = 1,
                    )
                }
                Spacer(GlanceModifier.height(2.dp))
                Text(
                    text = stepsText,
                    style =
                        TextStyle(
                            color = GlanceTheme.colors.onSurface,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.height(1.dp))
                Text(
                    text = goalText,
                    style =
                        TextStyle(
                            color = GlanceTheme.colors.onSurfaceVariant,
                            fontSize = 11.sp,
                        ),
                    maxLines = 1,
                )
            }
        }
    }
}

/** System widget entry point; Glance owns updates and state lifecycle. */
class StepsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StepsWidget()
}
