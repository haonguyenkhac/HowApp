package com.example.howapp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable

/**
 * Composed marker icon: a soft rarity-colored glow behind a solid badge circle,
 * with the entity's emoji centered on top — reads at a glance on the map without
 * needing a custom art asset pipeline (system emoji font does the rendering).
 */
fun emojiMarkerIcon(context: Context, emoji: String, badgeColorArgb: Int, sizeDp: Int = 46): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val size = (sizeDp * density)
    val sizePx = size.toInt()
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = size / 2f
    val cy = size / 2f

    // Soft outer glow
    val glowRadius = size / 2f
    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            cx, cy, glowRadius,
            intArrayOf(withAlpha(badgeColorArgb, 90), withAlpha(badgeColorArgb, 0)),
            floatArrayOf(0.5f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawCircle(cx, cy, glowRadius, glowPaint)

    // Solid badge circle
    val badgeRadius = size * 0.34f
    val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = badgeColorArgb
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, badgeRadius, badgePaint)

    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    canvas.drawCircle(cx, cy, badgeRadius, strokePaint)

    // Emoji glyph
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = badgeRadius * 1.25f
    }
    val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(emoji, cx, textY, textPaint)

    return BitmapDrawable(context.resources, bitmap)
}

private fun withAlpha(colorArgb: Int, alpha: Int): Int =
    (colorArgb and 0x00FFFFFF) or (alpha shl 24)
