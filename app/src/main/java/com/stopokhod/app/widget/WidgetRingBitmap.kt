package com.stopokhod.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.roundToInt

/** Draws the progress ring used by the Glance widget (Glance has no circular progress). */
internal object WidgetRingBitmap {
    fun create(
        context: Context,
        progress: Float,
        primary: Color,
        track: Color,
        center: Color,
    ): Bitmap {
        val density = context.resources.displayMetrics.density
        val size = (BITMAP_SIZE_DP * density).roundToInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        bitmap.density = context.resources.displayMetrics.densityDpi

        val canvas = Canvas(bitmap)
        val stroke = (STROKE_DP * density).coerceAtLeast(1f)
        val inset = stroke / 2f
        val oval = RectF(inset, inset, size - inset, size - inset)
        val paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
            }

        // A translucent disc keeps the text readable on any wallpaper; outside the ring stays transparent.
        Paint(Paint.ANTI_ALIAS_FLAG)
            .apply {
                style = Paint.Style.FILL
                color = center.toArgb()
            }.also { fill -> canvas.drawCircle(size / 2f, size / 2f, size / 2f, fill) }

        paint.color = track.toArgb()
        canvas.drawArc(oval, 0f, FULL_CIRCLE_DEGREES, false, paint)

        val clamped = progress.coerceIn(0f, 1f)
        if (clamped > 0f) {
            paint.color = primary.toArgb()
            canvas.drawArc(oval, START_ANGLE_DEGREES, FULL_CIRCLE_DEGREES * clamped, false, paint)
        }
        return bitmap
    }

    private const val BITMAP_SIZE_DP = 160

    private const val STROKE_DP = 14
    private const val FULL_CIRCLE_DEGREES = 360f
    private const val START_ANGLE_DEGREES = -90f
}
