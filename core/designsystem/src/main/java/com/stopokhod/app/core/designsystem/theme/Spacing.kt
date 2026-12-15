package com.stopokhod.app.core.designsystem.theme

import androidx.compose.ui.unit.dp

/** Spacing scale shared by screens and components (4 dp grid). */
object Spacing {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
}

/** Layout dimensions shared by screens. */
object Dimensions {
    val screenHorizontal = Spacing.xl
    val cardPadding = Spacing.lg
    val touchTarget = 48.dp
    val contentMaxWidth = 640.dp
    val calendarPlateHeight = 34.dp
    val iconSize = 24.dp
}
