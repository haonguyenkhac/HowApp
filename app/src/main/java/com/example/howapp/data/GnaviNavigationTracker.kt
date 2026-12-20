package com.example.howapp.data

import android.location.Location
import kotlin.math.roundToInt

/**
 * Bộ tính toán hướng dẫn đường kiểu Gnavi (turn-by-turn arrow + mốc khoảng cách + chống spam)
 * từ tọa độ GPS hiện tại tới một mục tiêu trên bản đồ (Yêu Thú, Linh Thú, Kỳ Ngộ, Linh Địa).
 */
object GnaviNavigationTracker {

    enum class MilestoneTier {
        FAR,          // > 100m
        APPROACHING,  // 41..100m
        NEAR,         // 16..40m
        ARRIVED       // <= 15m
    }

    data class NavUpdate(
        val targetId: String,
        val targetName: String,
        val targetEmoji: String,
        val distanceMeters: Int,
        val arrow: String,
        val directionLabel: String,
        val etaMinutes: Int,
        val milestone: MilestoneTier
    ) {
        fun notificationTitle(): String {
            return if (milestone == MilestoneTier.ARRIVED) {
                "$targetEmoji Đã tới $targetName (${distanceMeters}m)"
            } else {
                "$arrow ${distanceMeters}m • $targetEmoji $targetName"
            }
        }

        fun notificationBody(): String {
            return when (milestone) {
                MilestoneTier.ARRIVED -> "Đã vào tầm tương tác! Mở Bản Đồ để thu phục / khai mở."
                MilestoneTier.NEAR -> "$directionLabel • Sắp tới nơi (${distanceMeters}m)"
                else -> "$directionLabel • Đi bộ khoảng ~$etaMinutes phút"
            }
        }
    }

    data class LastPushSnapshot(
        val targetId: String,
        val distanceMeters: Int,
        val arrow: String,
        val milestone: MilestoneTier,
        val timestampMs: Long
    )

    private const val MIN_DISTANCE_DELTA_M = 15
    private const val MIN_DISTANCE_INTERVAL_MS = 4_000L
    private const val MIN_DIRECTION_INTERVAL_MS = 5_000L

    fun compute(
        targetId: String,
        targetName: String,
        targetEmoji: String,
        fromLat: Double,
        fromLng: Double,
        toLat: Double,
        toLng: Double,
        userHeadingDeg: Float?
    ): NavUpdate {
        val results = FloatArray(2)
        Location.distanceBetween(fromLat, fromLng, toLat, toLng, results)
        val distMeters = results[0].roundToInt().coerceAtLeast(0)
        val bearingDeg = ((results[1] % 360f) + 360f) % 360f

        val milestone = when {
            distMeters <= 15 -> MilestoneTier.ARRIVED
            distMeters <= 40 -> MilestoneTier.NEAR
            distMeters <= 100 -> MilestoneTier.APPROACHING
            else -> MilestoneTier.FAR
        }

        val (arrow, label) = if (userHeadingDeg != null && userHeadingDeg.isFinite()) {
            val rel = (((bearingDeg - userHeadingDeg) % 360f) + 540f) % 360f - 180f
            relativeDirectionFor(rel)
        } else {
            cardinalDirectionFor(bearingDeg)
        }

        val etaMinutes = ((distMeters / 75.0).roundToInt()).coerceAtLeast(1)
        return NavUpdate(
            targetId = targetId,
            targetName = targetName,
            targetEmoji = targetEmoji,
            distanceMeters = distMeters,
            arrow = arrow,
            directionLabel = label,
            etaMinutes = etaMinutes,
            milestone = milestone
        )
    }

    /**
     * Quyết định có đẩy cập nhật mới lên Mi Band 9 hay không và có rung cảnh báo mốc hay không.
     * Trả về Pair(shouldPush, shouldVibrate).
     */
    fun evaluatePush(previous: LastPushSnapshot?, current: NavUpdate, nowMs: Long): Pair<Boolean, Boolean> {
        if (previous == null || previous.targetId != current.targetId) {
            return true to true
        }
        if (previous.milestone != current.milestone) {
            val movingCloser = current.milestone.ordinal > previous.milestone.ordinal
            return true to movingCloser
        }
        val elapsed = nowMs - previous.timestampMs
        val distDelta = kotlin.math.abs(previous.distanceMeters - current.distanceMeters)
        if (distDelta >= MIN_DISTANCE_DELTA_M && elapsed >= MIN_DISTANCE_INTERVAL_MS) {
            return true to false
        }
        if (previous.arrow != current.arrow && elapsed >= MIN_DIRECTION_INTERVAL_MS) {
            return true to false
        }
        return false to false
    }

    internal fun relativeDirectionFor(relativeDeg: Float): Pair<String, String> = when {
        relativeDeg in -22.5f..22.5f -> "↑" to "Đi thẳng về phía trước"
        relativeDeg in 22.5f..67.5f -> "↗" to "Chếch sang phải"
        relativeDeg in 67.5f..112.5f -> "→" to "Rẽ phải"
        relativeDeg in 112.5f..157.5f -> "↘" to "Quay chéo về bên phải"
        relativeDeg in -67.5f..-22.5f -> "↖" to "Chếch sang trái"
        relativeDeg in -112.5f..-67.5f -> "←" to "Rẽ trái"
        relativeDeg in -157.5f..-112.5f -> "↙" to "Quay chéo về bên trái"
        else -> "↓" to "Quay ngược lại"
    }

    internal fun cardinalDirectionFor(bearingDeg: Float): Pair<String, String> = when {
        bearingDeg < 22.5f || bearingDeg >= 337.5f -> "↑" to "Hướng Bắc"
        bearingDeg < 67.5f -> "↗" to "Hướng Đông Bắc"
        bearingDeg < 112.5f -> "→" to "Hướng Đông"
        bearingDeg < 157.5f -> "↘" to "Hướng Đông Nam"
        bearingDeg < 202.5f -> "↓" to "Hướng Nam"
        bearingDeg < 247.5f -> "↙" to "Hướng Tây Nam"
        bearingDeg < 292.5f -> "←" to "Hướng Tây"
        else -> "↖" to "Hướng Tây Bắc"
    }
}
