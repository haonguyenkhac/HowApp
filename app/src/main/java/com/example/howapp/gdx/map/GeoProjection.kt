package com.example.howapp.gdx.map

import kotlin.math.cos
import kotlin.math.PI

/**
 * Chiếu toạ độ địa lý sang hệ mét cục bộ quanh một điểm gốc, để dựng cảnh 3D.
 *
 * Dùng xấp xỉ phẳng (equirectangular) thay vì Mercator: trong bán kính vài trăm mét quanh
 * Đạo Hữu, sai số của phép xấp xỉ này dưới mức một pixel, mà bù lại phép biến đổi là tuyến
 * tính nên dựng mesh và chiếu ngược lại đều rẻ.
 *
 * Hệ trục thế giới: X sang đông, Z sang **nam** (vì trục Z của OpenGL hướng về phía người
 * xem), Y là chiều cao. Nhờ vậy góc la bàn (0° = Bắc, tăng theo chiều kim đồng hồ) map
 * thẳng sang góc quay quanh trục Y.
 */
class GeoProjection(val originLat: Double, val originLng: Double) {

    private val metersPerDegreeLat = 110_540.0
    private val metersPerDegreeLng = 111_320.0 * cos(originLat * PI / 180.0)

    fun toWorldX(lng: Double): Float = ((lng - originLng) * metersPerDegreeLng).toFloat()

    /** Bắc là -Z, nên vĩ độ lớn hơn cho Z nhỏ hơn. */
    fun toWorldZ(lat: Double): Float = (-(lat - originLat) * metersPerDegreeLat).toFloat()

    fun toLat(worldZ: Float): Double = originLat - (worldZ / metersPerDegreeLat)

    fun toLng(worldX: Float): Double = originLng + (worldX / metersPerDegreeLng)

    /** Khoảng cách phẳng theo mét giữa hai toạ độ địa lý, dùng để lọc theo bán kính. */
    fun metersBetween(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dx = (lng2 - lng1) * metersPerDegreeLng
        val dz = (lat2 - lat1) * metersPerDegreeLat
        return kotlin.math.sqrt(dx * dx + dz * dz)
    }
}
