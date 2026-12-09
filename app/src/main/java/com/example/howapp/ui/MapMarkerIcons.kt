package com.example.howapp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache

private val markerBitmapCache = LruCache<String, Bitmap>(64)

/**
 * Marker có chiều sâu giả: badge được **nâng cao khỏi mặt đất** và có bóng đổ hình bầu dục
 * bên dưới, nối với nhau bằng một cuống mảnh.
 *
 * Đây là mẹo tạo cảm giác 3D không cần camera nghiêng: mắt đọc "bóng nằm trên đất + vật thể
 * nổi phía trên bóng" thành chiều sâu, giống cách Pokémon GO cho Pokémon đứng trên mặt bản đồ.
 * Điểm neo của marker phải đặt ở **đáy** ảnh (nơi có bóng) để bóng trùng đúng toạ độ GPS.
 */
fun emojiMarkerIcon(
    context: Context,
    emoji: String,
    badgeColorArgb: Int,
    sizeDp: Int = 52
): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val cacheKey = "emoji:$emoji:$badgeColorArgb:$sizeDp:$density"
    markerBitmapCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { cached ->
        return BitmapDrawable(context.resources, cached)
    }
    val width = sizeDp * density
    // Cao hơn rộng để có chỗ cho phần nâng lên và bóng đổ.
    val height = width * 1.36f
    val bitmap = Bitmap.createBitmap(width.toInt().coerceAtLeast(1), height.toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val cx = width / 2f
    val groundY = height - (6f * density)
    val badgeCy = width * 0.46f
    val badgeRadius = width * 0.30f

    // --- Bóng đổ trên mặt đất ---
    val shadowRect = RectF(
        cx - badgeRadius * 0.85f, groundY - badgeRadius * 0.3f,
        cx + badgeRadius * 0.85f, groundY + badgeRadius * 0.3f
    )
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(android.graphics.Color.BLACK, 92)
    }
    canvas.drawOval(shadowRect, shadowPaint)

    // Vòng linh khí loang trên mặt đất, cùng màu độ hiếm.
    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * density
        color = withAlpha(badgeColorArgb, 120)
    }
    canvas.drawOval(shadowRect, ringPaint)

    // --- Cuống nối bóng với badge, cho biết vật thể đang nổi lên ---
    val stemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 1.4f * density
        color = withAlpha(badgeColorArgb, 110)
    }
    canvas.drawLine(cx, badgeCy + badgeRadius, cx, groundY - badgeRadius * 0.18f, stemPaint)

    // --- Hào quang quanh badge ---
    val glowRadius = badgeRadius * 1.75f
    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            cx, badgeCy, glowRadius,
            intArrayOf(withAlpha(badgeColorArgb, 105), withAlpha(badgeColorArgb, 0)),
            floatArrayOf(0.45f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawCircle(cx, badgeCy, glowRadius, glowPaint)

    // --- Badge ---
    val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = badgeColorArgb
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, badgeCy, badgeRadius, badgePaint)

    // Bắt sáng phía trên cho badge trông tròn khối thay vì phẳng.
    val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            cx, badgeCy - badgeRadius * 0.45f, badgeRadius,
            intArrayOf(withAlpha(android.graphics.Color.WHITE, 110), withAlpha(android.graphics.Color.WHITE, 0)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawCircle(cx, badgeCy, badgeRadius, highlightPaint)

    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(android.graphics.Color.WHITE, 220)
        style = Paint.Style.STROKE
        strokeWidth = 1.8f * density
    }
    canvas.drawCircle(cx, badgeCy, badgeRadius, strokePaint)

    // --- Emoji ---
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = badgeRadius * 1.2f
    }
    val textY = badgeCy - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(emoji, cx, textY, textPaint)

    markerBitmapCache.put(cacheKey, bitmap)
    return BitmapDrawable(context.resources, bitmap)
}

/**
 * Marker linh địa: một trụ khí mảnh trên bệ lục giác, cố ý **khác hình dáng hẳn** với marker
 * tao ngộ. Linh địa là địa hình cố định của thế giới, còn tao ngộ là thứ đến rồi đi — hai vai
 * trò khác nhau thì không nên trông giống nhau.
 */
fun linhDiaMarkerIcon(
    context: Context,
    emoji: String,
    accentArgb: Int,
    sizeDp: Int = 44
): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val cacheKey = "linhdia:$emoji:$accentArgb:$sizeDp:$density"
    markerBitmapCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { cached ->
        return BitmapDrawable(context.resources, cached)
    }
    val width = sizeDp * density
    val height = width * 1.5f
    val bitmap = Bitmap.createBitmap(width.toInt().coerceAtLeast(1), height.toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = width / 2f
    val groundY = height - 4f * density
    val baseRadius = width * 0.30f

    // Bệ trên mặt đất
    val baseRect = RectF(
        cx - baseRadius, groundY - baseRadius * 0.34f,
        cx + baseRadius, groundY + baseRadius * 0.34f
    )
    canvas.drawOval(baseRect, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(accentArgb, 70)
    })
    canvas.drawOval(baseRect, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f * density
        color = withAlpha(accentArgb, 190)
    })

    // Trụ khí vươn lên từ bệ
    val pillarTop = width * 0.30f
    canvas.drawRect(
        cx - 1.6f * density, pillarTop, cx + 1.6f * density, groundY,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx, pillarTop, cx, groundY,
                withAlpha(accentArgb, 20), withAlpha(accentArgb, 150),
                Shader.TileMode.CLAMP
            )
        }
    )

    // Biểu tượng trên đỉnh trụ
    val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = width * 0.40f
    }
    val glyphY = pillarTop - (glyphPaint.descent() + glyphPaint.ascent()) / 2f
    canvas.drawCircle(cx, pillarTop, width * 0.27f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            cx, pillarTop, width * 0.27f,
            intArrayOf(withAlpha(accentArgb, 130), withAlpha(accentArgb, 0)),
            floatArrayOf(0.4f, 1f), Shader.TileMode.CLAMP
        )
    })
    canvas.drawText(emoji, cx, glyphY, glyphPaint)

    markerBitmapCache.put(cacheKey, bitmap)
    return BitmapDrawable(context.resources, bitmap)
}

/**
 * Marker của Đạo Hữu: đài sen dưới chân cộng một nêm chỉ hướng đang nhìn — cùng vai trò với
 * hình quạt chỉ hướng của Pokémon GO, giúp biết mình đang xoay về đâu khi bản đồ tự quay.
 * Nêm hướng lên đỉnh ảnh; osmdroid sẽ quay cả marker theo góc la bàn.
 */
fun playerMarkerIcon(
    context: Context,
    accentArgb: Int,
    sizeDp: Int = 60
): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val size = sizeDp * density
    val bitmap = Bitmap.createBitmap(size.toInt().coerceAtLeast(1), size.toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = size / 2f
    val cy = size / 2f
    val baseRadius = size * 0.20f

    val conePath = Path().apply {
        moveTo(cx, cy - size * 0.46f)
        lineTo(cx - size * 0.15f, cy - size * 0.12f)
        lineTo(cx + size * 0.15f, cy - size * 0.12f)
        close()
    }
    val conePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            cx, cy - size * 0.46f, cx, cy - size * 0.12f,
            withAlpha(accentArgb, 30), withAlpha(accentArgb, 170),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawPath(conePath, conePaint)

    // Hào quang chân đế
    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            cx, cy, baseRadius * 2.4f,
            intArrayOf(withAlpha(accentArgb, 120), withAlpha(accentArgb, 0)),
            floatArrayOf(0.35f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawCircle(cx, cy, baseRadius * 2.4f, glowPaint)

    // Đài sen: hai vòng đồng tâm
    val discPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(accentArgb, 235)
    }
    canvas.drawCircle(cx, cy, baseRadius, discPaint)

    val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(android.graphics.Color.WHITE, 230)
    }
    canvas.drawCircle(cx, cy, baseRadius * 0.45f, innerPaint)

    val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = withAlpha(android.graphics.Color.WHITE, 200)
    }
    canvas.drawCircle(cx, cy, baseRadius, outlinePaint)

    return BitmapDrawable(context.resources, bitmap)
}

private fun withAlpha(colorArgb: Int, alpha: Int): Int =
    (colorArgb and 0x00FFFFFF) or (alpha shl 24)
