package com.stopokhod.app.ui

import androidx.compose.ui.graphics.Color
import com.stopokhod.app.core.designsystem.theme.StopokhodDarkColors
import com.stopokhod.app.core.designsystem.theme.StopokhodLightColors
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/** WCAG AA contrast regression for the brand palette (docs/UI_AUDIT.md §2.1–2.2). */
class ThemeContrastTest {
    @Test
    fun `light theme text and primary buttons meet WCAG AA`() {
        val scheme = StopokhodLightColors
        assertContrast("primary on surface", scheme.primary, scheme.surface)
        assertContrast("onPrimary on primary", scheme.onPrimary, scheme.primary)
        assertContrast("secondary on surface", scheme.secondary, scheme.surface)
        assertContrast("onSecondary on secondary", scheme.onSecondary, scheme.secondary)
        assertContrast("onSurface on surface", scheme.onSurface, scheme.surface)
        assertContrast("onSurfaceVariant on surface", scheme.onSurfaceVariant, scheme.surface)
        assertContrast("onSurfaceVariant on surfaceVariant", scheme.onSurfaceVariant, scheme.surfaceVariant)
        assertContrast("onPrimaryContainer on primaryContainer", scheme.onPrimaryContainer, scheme.primaryContainer)
        assertContrast(
            "onSecondaryContainer on secondaryContainer",
            scheme.onSecondaryContainer,
            scheme.secondaryContainer,
        )
        assertContrast("error on surface", scheme.error, scheme.surface)
        assertContrast("onError on error", scheme.onError, scheme.error)
    }

    @Test
    fun `dark theme text and buttons meet WCAG AA`() {
        val scheme = StopokhodDarkColors
        assertContrast("primary on surface", scheme.primary, scheme.surface)
        assertContrast("onPrimary on primary", scheme.onPrimary, scheme.primary)
        assertContrast("secondary on surface", scheme.secondary, scheme.surface)
        assertContrast("onSurface on surface", scheme.onSurface, scheme.surface)
        assertContrast("onSurfaceVariant on surface", scheme.onSurfaceVariant, scheme.surface)
        assertContrast("onSurfaceVariant on surfaceVariant", scheme.onSurfaceVariant, scheme.surfaceVariant)
        assertContrast(
            "onSecondaryContainer on secondaryContainer",
            scheme.onSecondaryContainer,
            scheme.secondaryContainer,
        )
        assertContrast("error on surface", scheme.error, scheme.surface)
    }

    @Test
    fun `brand containers are warm and not material purple`() {
        val light = StopokhodLightColors
        val dark = StopokhodDarkColors

        assertTrue(
            "light secondaryContainer must stay warm",
            light.secondaryContainer.red > light.secondaryContainer.blue,
        )
        assertTrue("dark secondaryContainer must stay warm", dark.secondaryContainer.red > dark.secondaryContainer.blue)
        assertTrue("light surfaceContainer must stay warm", light.surfaceContainer.red > light.surfaceContainer.blue)
    }

    private fun assertContrast(
        label: String,
        foreground: Color,
        background: Color,
    ) {
        val ratio = contrast(foreground, background)
        assertTrue("$label contrast $ratio < 4.5", ratio >= 4.5)
    }

    private fun contrast(
        first: Color,
        second: Color,
    ): Double {
        val a = luminance(first)
        val b = luminance(second)
        val lighter = maxOf(a, b)
        val darker = minOf(a, b)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun luminance(color: Color): Double {
        val r = linear(color.red.toDouble())
        val g = linear(color.green.toDouble())
        val b = linear(color.blue.toDouble())
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun linear(channel: Double): Double =
        if (channel <= 0.03928) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)
}
