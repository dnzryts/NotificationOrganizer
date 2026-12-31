package com.notificationorganizer.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/** Colour themes for the home-screen widget. */
enum class WidgetTheme(val label: String, val start: Color, val end: Color, val darkText: Boolean) {
    INDIGO("Indigo", Color(0xFF4338CA), Color(0xFF7C3AED), false),
    OCEAN("Ocean", Color(0xFF0F766E), Color(0xFF2563EB), false),
    SUNSET("Sunset", Color(0xFFEA580C), Color(0xFFDB2777), false),
    DARK("Dark", Color(0xFF17171D), Color(0xFF2B2B36), false),
    LIGHT("Light", Color(0xFFFFFFFF), Color(0xFFEDEDF5), true);

    companion object {
        fun from(name: String?) = entries.firstOrNull { it.name == name } ?: INDIGO
    }
}

data class WidgetStyle(val theme: WidgetTheme, val opacity: Float) {
    /** Text stays readable on a see-through widget: dark text only when the light card is mostly solid. */
    val darkText: Boolean get() = theme.darkText && opacity >= 0.5f
}

/**
 * Draws the widget card (gradient + rounded corners + chosen opacity) at the widget's own size,
 * so the corners are never stretched. Returns null when the background is fully transparent.
 */
fun widgetBackground(context: Context, widthDp: Float, heightDp: Float, style: WidgetStyle, roundCorners: Boolean = true): Bitmap? {
    if (style.opacity <= 0.01f) return null
    // Cap the scale to keep the bitmap small (RemoteViews have a memory budget); a gradient doesn't need full DPI.
    val scale = context.resources.displayMetrics.density.coerceAtMost(2f)
    val w = (widthDp * scale).toInt().coerceIn(1, 1400)
    val h = (heightDp * scale).toInt().coerceIn(1, 1400)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), style.theme.start.toArgb(), style.theme.end.toArgb(), Shader.TileMode.CLAMP)
        alpha = (style.opacity * 255).toInt().coerceIn(0, 255)
    }
    val r = if (roundCorners) 22f * scale else 0f
    Canvas(bmp).drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, paint)
    return bmp
}
