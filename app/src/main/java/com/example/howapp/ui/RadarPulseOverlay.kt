package com.example.howapp.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay

/**
 * Draws a sonar-style radar ripple anchored to the player's real position on the
 * map itself (in map/geo space, so it pans and zooms correctly with the map),
 * instead of a fixed mini-map widget in a screen corner.
 *
 * [center]/[phase] are mutated from outside (Compose) each frame; [mapView.invalidate]
 * must be called after mutating them to trigger a redraw, since Overlay.draw is only
 * invoked by osmdroid's own render loop.
 */
class RadarPulseOverlay(private val maxRadiusMeters: Double) : Overlay() {

    var center: GeoPoint? = null
    var phase: Float = 0f

    /** Sai số định vị hệ thống báo về; vẽ thành vùng mờ quanh Đạo Hữu như Google Maps. */
    var accuracyMeters: Float? = null

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val accuracyFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x22_00_FF_FF
    }
    private val screenPoint = Point()

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return
        val geoCenter = center ?: return

        mapView.projection.toPixels(geoCenter, screenPoint)
        val pxPerMeter = mapView.projection.metersToEquatorPixels(1f)
        val maxRadiusPx = (maxRadiusMeters * pxPerMeter).toFloat()
        if (maxRadiusPx <= 0f) return

        // Vùng sai số định vị — vẽ trước để nằm dưới các vòng radar.
        accuracyMeters?.let { accuracy ->
            val accuracyPx = (accuracy * pxPerMeter)
            if (accuracyPx > 1f) {
                canvas.drawCircle(screenPoint.x.toFloat(), screenPoint.y.toFloat(), accuracyPx, accuracyFillPaint)
            }
        }

        // Static boundary ring — the edge of the player's "radar" detection range.
        ringPaint.color = 0x30_00_FF_FF
        ringPaint.strokeWidth = 3f
        canvas.drawCircle(screenPoint.x.toFloat(), screenPoint.y.toFloat(), maxRadiusPx, ringPaint)

        // Two ripples offset half a cycle apart for a continuous expanding-pulse feel.
        for (offset in floatArrayOf(0f, 0.5f)) {
            val p = (phase + offset) % 1f
            val radiusPx = p * maxRadiusPx
            val alpha = ((1f - p) * 130).toInt().coerceIn(0, 255)
            ringPaint.color = (alpha shl 24) or 0x00FFFF
            ringPaint.strokeWidth = 4f
            canvas.drawCircle(screenPoint.x.toFloat(), screenPoint.y.toFloat(), radiusPx, ringPaint)
        }
    }
}
