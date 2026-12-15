package com.stopokhod.app.widget

import android.content.Context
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
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.material3.ColorProviders
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.stopokhod.app.core.designsystem.theme.StopokhodDarkColors
import com.stopokhod.app.core.designsystem.theme.StopokhodLightColors
import com.stopokhod.app.ui.MainActivity

/**
 * Square home-screen widget: the progress ring fills the tile and shows today's steps, the daily
 * goal and percent inside it, like the Today screen. The background stays transparent.
 */
private const val RING_CENTER_ALPHA = 0.82f
private const val RING_TRACK_ALPHA = 0.16f

class StepsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val snapshot = loadStepsWidgetSnapshot(context)
        val scheme = if (context.isNightMode()) StopokhodDarkColors else StopokhodLightColors
        val ring =
            ImageProvider(
                WidgetRingBitmap.create(
                    context = context,
                    progress = snapshot.data.progress,
                    primary = scheme.primary,
                    track = scheme.onSurface.copy(alpha = RING_TRACK_ALPHA),
                    center = scheme.surface.copy(alpha = RING_CENTER_ALPHA),
                ),
            )
        provideContent {
            WidgetContent(
                ring = ring,
                stepsText = snapshot.stepsText,
                goalText = snapshot.goalText,
                percentText = snapshot.percentText,
                description = snapshot.description,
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
                .padding(2.dp)
                .clickable(actionStartActivity<MainActivity>())
                .semantics { contentDescription = description }
        Box(modifier = rootModifier, contentAlignment = Alignment.Center) {
            Image(provider = ring, contentDescription = null, modifier = GlanceModifier.fillMaxSize())
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = stepsText,
                    style =
                        TextStyle(
                            color = GlanceTheme.colors.onSurface,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.height(2.dp))
                Text(
                    text = goalText,
                    style =
                        TextStyle(
                            color = GlanceTheme.colors.onSurfaceVariant,
                            fontSize = 11.sp,
                        ),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.height(2.dp))
                Text(
                    text = percentText,
                    style =
                        TextStyle(
                            color = GlanceTheme.colors.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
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
