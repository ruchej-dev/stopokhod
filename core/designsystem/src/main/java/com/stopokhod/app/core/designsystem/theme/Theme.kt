package com.stopokhod.app.core.designsystem.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** Brand orange used for decorative fills only; text and primary actions use darker tones. */
val BrandOrange = Color(0xFFFF7A1A)

/** Lighter brand orange that keeps AA contrast on dark surfaces. */
val BrandOrangeLight = Color(0xFFFF9A4D)

/**
 * Light palette.
 *
 * `primary` is a darker orange (#C2410C) so white text on primary buttons and orange text on
 * white both meet WCAG AA (5.18:1); the bright brand orange stays available for fills.
 */
val StopokhodLightColors =
    lightColorScheme(
        primary = Color(0xFFC2410C),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFFE0C7),
        onPrimaryContainer = Color(0xFF3A1B00),
        secondary = Color(0xFF2E7D32),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFFFE8D2),
        onSecondaryContainer = Color(0xFF3A1B00),
        tertiary = Color(0xFF6B4F3A),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFF0DFCE),
        onTertiaryContainer = Color(0xFF2A1B0E),
        background = Color(0xFFF7F2EC),
        onBackground = Color(0xFF1C1B1A),
        surface = Color.White,
        onSurface = Color(0xFF1C1B1A),
        surfaceVariant = Color(0xFFF0E8DE),
        onSurfaceVariant = Color(0xFF6B625C),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFBF8F4),
        surfaceContainer = Color(0xFFF4EEE7),
        surfaceContainerHigh = Color(0xFFEEE7DF),
        surfaceContainerHighest = Color(0xFFE8E0D7),
        outline = Color(0xFF8C7F73),
        outlineVariant = Color(0xFFDCD2C7),
        error = Color(0xFFB3261E),
        onError = Color.White,
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        inverseSurface = Color(0xFF32302E),
        inverseOnSurface = Color(0xFFF5EFE9),
        inversePrimary = Color(0xFFFFB784),
        scrim = Color.Black,
    )

/** Dark palette: warm neutrals around the brand orange, complete set of M3 roles. */
val StopokhodDarkColors =
    darkColorScheme(
        primary = BrandOrangeLight,
        onPrimary = Color(0xFF3A1B00),
        primaryContainer = Color(0xFF6A3B00),
        onPrimaryContainer = Color(0xFFFFE0C7),
        secondary = Color(0xFF81C784),
        onSecondary = Color(0xFF00390F),
        secondaryContainer = Color(0xFF4A3524),
        onSecondaryContainer = Color(0xFFFFDCC2),
        tertiary = Color(0xFFD8C2A8),
        onTertiary = Color(0xFF3A2A18),
        tertiaryContainer = Color(0xFF52402C),
        onTertiaryContainer = Color(0xFFF2E0C9),
        background = Color(0xFF141210),
        onBackground = Color(0xFFEDE6E1),
        surface = Color(0xFF1E1B19),
        onSurface = Color(0xFFEDE6E1),
        surfaceVariant = Color(0xFF332E2A),
        onSurfaceVariant = Color(0xFFB8AFA8),
        surfaceContainerLowest = Color(0xFF0F0E0D),
        surfaceContainerLow = Color(0xFF1A1716),
        surfaceContainer = Color(0xFF211D1A),
        surfaceContainerHigh = Color(0xFF2A2521),
        surfaceContainerHighest = Color(0xFF332E2A),
        outline = Color(0xFF9C9087),
        outlineVariant = Color(0xFF4E4640),
        error = Color(0xFFF2B8B5),
        onError = Color(0xFF601410),
        errorContainer = Color(0xFF8C1D18),
        onErrorContainer = Color(0xFFF9DEDC),
        inverseSurface = Color(0xFFEDE6E1),
        inverseOnSurface = Color(0xFF32302E),
        inversePrimary = Color(0xFFA8450D),
        scrim = Color.Black,
    )

/**
 * Semantic roles that Material 3 does not name: success feedback, chart series and map markers.
 *
 * Keeps green/red from being overloaded implicitly in screens: "success" is not the same role as
 * "speed chart series", even when both reuse the secondary hue.
 */
@Immutable
data class ExtendedColors(
    val success: Color,
    val chartDistance: Color,
    val chartSpeed: Color,
    val markerStart: Color,
    val markerFinish: Color,
)

val LightExtendedColors =
    ExtendedColors(
        success = StopokhodLightColors.secondary,
        chartDistance = StopokhodLightColors.primary,
        chartSpeed = StopokhodLightColors.secondary,
        markerStart = StopokhodLightColors.secondary,
        markerFinish = StopokhodLightColors.error,
    )

val DarkExtendedColors =
    ExtendedColors(
        success = StopokhodDarkColors.secondary,
        chartDistance = StopokhodDarkColors.primary,
        chartSpeed = StopokhodDarkColors.secondary,
        markerStart = StopokhodDarkColors.secondary,
        markerFinish = StopokhodDarkColors.error,
    )

val LocalExtendedColors = staticCompositionLocalOf { LightExtendedColors }

/** Semantic colors of the active theme, e.g. `MaterialTheme.extendedColors.success`. */
val MaterialTheme.extendedColors: ExtendedColors
    @Composable
    @ReadOnlyComposable
    get() = LocalExtendedColors.current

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
    val extended = if (darkTheme) DarkExtendedColors else LightExtendedColors
    CompositionLocalProvider(LocalExtendedColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = StopokhodTypography,
            shapes = StopokhodShapes,
            content = content,
        )
    }
}
