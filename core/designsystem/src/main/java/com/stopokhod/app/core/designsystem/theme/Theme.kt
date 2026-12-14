package com.stopokhod.app.core.designsystem.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val Orange = Color(0xFFFF7A1A)
private val OrangeLight = Color(0xFFFF9A4D)

val StopokhodLightColors =
    lightColorScheme(
        primary = Orange,
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFFE0C7),
        onPrimaryContainer = Color(0xFF3A1B00),
        secondary = Color(0xFF2E7D32),
        background = Color(0xFFFDFBF8),
        surface = Color.White,
        onSurface = Color(0xFF1C1B1A),
        onSurfaceVariant = Color(0xFF6B625C),
        surfaceVariant = Color(0xFFF0EAE3),
    )

val StopokhodDarkColors =
    darkColorScheme(
        primary = OrangeLight,
        onPrimary = Color(0xFF3A1B00),
        primaryContainer = Color(0xFF5C3400),
        onPrimaryContainer = Color(0xFFFFE0C7),
        secondary = Color(0xFF81C784),
        background = Color(0xFF141210),
        surface = Color(0xFF1E1B19),
        onSurface = Color(0xFFEDE6E1),
        onSurfaceVariant = Color(0xFFB8AFA8),
        surfaceVariant = Color(0xFF332E2A),
    )

/**
 * Material 3 theme with the brand palette, optional dynamic color and shared typography/shapes.
 *
 * Dynamic color is opt-in and off by default so the brand palette stays stable (B9).
 */
@Composable
fun StopokhodTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme =
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                val context = LocalContext.current
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }

            darkTheme -> {
                StopokhodDarkColors
            }

            else -> {
                StopokhodLightColors
            }
        }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = StopokhodTypography,
        shapes = StopokhodShapes,
        content = content,
    )
}
