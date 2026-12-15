package com.stopokhod.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.material3.ColorProviders
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.stopokhod.app.core.designsystem.theme.StopokhodDarkColors
import com.stopokhod.app.core.designsystem.theme.StopokhodLightColors
import com.stopokhod.app.ui.MainActivity

/** Rectangular compact home-screen widget: big step count and small goal percent. */
class StepsCompactWidget : GlanceAppWidget() {
    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val snapshot = loadStepsWidgetSnapshot(context)
        val scheme = if (context.isNightMode()) StopokhodDarkColors else StopokhodLightColors
        val plate = ColorProvider(scheme.surface.copy(alpha = PLATE_ALPHA))
        provideContent {
            CompactWidgetContent(
                stepsText = snapshot.stepsText,
                percentText = snapshot.percentText,
                description = snapshot.description,
                plate = plate,
            )
        }
    }
}

@Composable
private fun CompactWidgetContent(
    stepsText: String,
    percentText: String,
    description: String,
    plate: ColorProvider,
) {
    GlanceTheme(colors = ColorProviders(light = StopokhodLightColors, dark = StopokhodDarkColors)) {
        val rootModifier =
            GlanceModifier
                .fillMaxSize()
                .background(plate)
                .cornerRadius(20.dp)
                .padding(10.dp)
                .clickable(actionStartActivity<MainActivity>())
                .semantics { contentDescription = description }
        Box(modifier = rootModifier, contentAlignment = Alignment.Center) {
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
            Row(
                modifier = GlanceModifier.fillMaxSize(),
                horizontalAlignment = Alignment.End,
                verticalAlignment = Alignment.Top,
            ) {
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

private const val PLATE_ALPHA = 0.62f

/** System widget entry point; Glance owns updates and state lifecycle. */
class StepsCompactWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StepsCompactWidget()
}
