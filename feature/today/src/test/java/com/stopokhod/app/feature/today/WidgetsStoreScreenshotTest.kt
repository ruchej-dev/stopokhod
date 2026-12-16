package com.stopokhod.app.feature.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.captureRoboImage
import com.stopokhod.app.core.designsystem.theme.StopokhodLightColors
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** RuStore screenshot showing both home-screen widgets on a neutral wallpaper. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "ru-w411dp-h731dp-420dpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetsStoreScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `rustore widgets ru`() {
        rule.setContent { WidgetsPromo() }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("rustore_widgets_ru.png")
    }
}

@Composable
private fun WidgetsPromo() {
    val colors = StopokhodLightColors
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFFFFF7EE), Color(0xFFF0E1D1), Color(0xFFE7D4C1)),
                    ),
                ),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                color = colors.primary.copy(alpha = 0.06f),
                radius = size.width * 0.55f,
                center = Offset(size.width * 0.92f, size.height * 0.2f),
            )
            drawCircle(
                color = colors.secondary.copy(alpha = 0.07f),
                radius = size.width * 0.45f,
                center = Offset(size.width * 0.05f, size.height * 0.8f),
            )
        }
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(42.dp))
            Text(
                text = "Виджеты на главный экран",
                color = colors.onBackground,
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Шаги, цель и прогресс — без открытия приложения",
                color = colors.onSurfaceVariant,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(48.dp))
            WidgetRing(steps = "12 480", goal = "из 10 000 шагов", percent = "125%")
            Spacer(Modifier.height(10.dp))
            Text(text = "2×2", color = colors.onSurfaceVariant, fontSize = 13.sp)
            Spacer(Modifier.height(40.dp))
            WidgetCompact(steps = "12 480", percent = "125%")
            Spacer(Modifier.height(10.dp))
            Text(text = "2×1", color = colors.onSurfaceVariant, fontSize = 13.sp)
        }
    }
}

@Composable
private fun WidgetRing(
    steps: String,
    goal: String,
    percent: String,
) {
    val colors = StopokhodLightColors
    Box(
        modifier = Modifier.size(248.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 19.dp.toPx()
            val radius = (size.minDimension - stroke) / 2f
            val topLeft = Offset((size.width - radius * 2f) / 2f, (size.height - radius * 2f) / 2f)
            drawCircle(
                color = colors.onSurface.copy(alpha = 0.16f),
                radius = radius,
                center = Offset(size.width / 2f, size.height / 2f),
                style = Stroke(width = stroke),
            )
            drawCircle(
                color = colors.surface.copy(alpha = 0.82f),
                radius = radius - stroke / 2f,
                center = Offset(size.width / 2f, size.height / 2f),
            )
            drawArc(
                color = colors.primary,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = steps,
                color = colors.onSurface,
                fontSize = 38.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(2.dp))
            Text(text = goal, color = colors.onSurfaceVariant, fontSize = 13.sp)
            Spacer(Modifier.height(3.dp))
            Text(
                text = percent,
                color = colors.primary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun WidgetCompact(
    steps: String,
    percent: String,
) {
    val colors = StopokhodLightColors
    Box(
        modifier =
            Modifier
                .width(300.dp)
                .height(132.dp)
                .shadow(12.dp, RoundedCornerShape(24.dp))
                .background(colors.surface.copy(alpha = 0.94f), RoundedCornerShape(24.dp)),
    ) {
        Text(
            text = steps,
            color = colors.onSurface,
            fontSize = 40.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.Center),
        )
        Text(
            text = percent,
            color = colors.primary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 18.dp, end = 20.dp),
        )
    }
}
