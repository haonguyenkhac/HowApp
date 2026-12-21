package com.example.howapp.data

import android.content.SharedPreferences
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Giao thức JSON 2 chiều (phiên bản 1) giữa ứng dụng Android HowAPP và
 * mini-app mặt đồng hồ động Xiaomi Vela (miband9-vela) trên Mi Band 9.
 *
 * Dùng org.json chuẩn của Android để không phải kéo thêm dependency Gradle.
 */
object WatchSyncProtocol {
    const val PROTOCOL_VERSION = 1

    const val TYPE_SYNC_STATE = "SYNC_STATE"
    const val TYPE_WATCH_REPORT = "WATCH_REPORT"

    /** Action broadcast khi HowAPP đẩy trạng thái tu luyện mới sang cầu nối (Notify / Tasker / Interconnect). */
    const val ACTION_WATCH_PUSH_STATE = "com.aistudio.howapp.xianxia.WATCH_PUSH_STATE"

    /** Action broadcast cầu nối dùng để gửi báo cáo delta từ Mi Band 9 ngược về HowAPP. */
    const val ACTION_WATCH_REPORT = "com.aistudio.howapp.xianxia.WATCH_REPORT"

    const val EXTRA_PAYLOAD = "payload"
    const val EXTRA_BRIDGE_TOKEN = "bridge_token"

    const val PREF_BRIDGE_TOKEN = "WATCH_BRIDGE_TOKEN"
    const val PREF_ALERTS_ENABLED = "WATCH_ALERTS_ENABLED"
    const val PREF_LAST_SYNC_MS = "WATCH_LAST_SYNC_MS"
    const val PREF_LAST_REPORT_TS = "WATCH_LAST_REPORT_TS"
    const val PREF_LAST_EXPORT_JSON = "WATCH_LAST_EXPORT_JSON"
    const val PREF_PENDING_REPORT_JSON = "WATCH_PENDING_REPORT_JSON"
    const val PREF_GNAVI_BAND_NAME = "GNAVI_BAND_NAME"
    const val PREF_GNAVI_BAND_ADDR = "GNAVI_BAND_ADDR"
    const val PREF_GNAVI_ENABLED = "GNAVI_BRIDGE_ENABLED"

    private const val MAX_DELTA_STEPS = 100_000
    private const val MAX_MEDITATION_MINUTES = 720
    private const val MAX_HEART_RATE = 240
    private const val TOKEN_BYTES = 8

    data class WatchSnapshot(
        val userName: String,
        val level: Int,
        val realm: String,
        val totalExp: Float,
        val expGoal: Float,
        val path: String,
        val dominantQi: String,
        val expMultiplier: Float,
        val hp: Int,
        val maxHp: Int,
        val mp: Int,
        val maxMp: Int,
        val steps: Int,
        val heartRate: Int,
        val spo2: Int,
        val standingLinhDia: String,
        val weatherName: String,
        val breakthroughReady: Boolean,
        val navTarget: String = "",
        val navArrow: String = "",
        val navDistanceMeters: Int = 0,
        val navHint: String = "",
        val navEtaMinutes: Int = 0,
        val navMilestone: String = "",
        val timestamp: Long = System.currentTimeMillis()
    ) {
        fun toJsonString(): String {
            return JSONObject().apply {
                put("v", PROTOCOL_VERSION)
                put("type", TYPE_SYNC_STATE)
                put("userName", userName.take(32))
                put("level", level.coerceAtLeast(1))
                put("realm", realm.take(48))
                put("totalExp", totalExp.coerceAtLeast(0f).toDouble())
                put("expGoal", expGoal.coerceAtLeast(1f).toDouble())
                put("path", path)
                put("dominantQi", dominantQi)
                put("expMultiplier", expMultiplier.coerceIn(0.1f, 20f).toDouble())
                put("hp", hp.coerceAtLeast(0))
                put("maxHp", maxHp.coerceAtLeast(1))
                put("mp", mp.coerceAtLeast(0))
                put("maxMp", maxMp.coerceAtLeast(1))
                put("steps", steps.coerceAtLeast(0))
                put("heartRate", heartRate.coerceIn(0, MAX_HEART_RATE))
                put("spo2", spo2.coerceIn(0, 100))
                put("standingLinhDia", standingLinhDia.take(48))
                put("weatherName", weatherName.take(32))
                put("breakthroughReady", breakthroughReady)
                if (navTarget.isNotBlank()) {
                    put("navTarget", navTarget.take(40))
                    put("navArrow", navArrow.take(4))
                    put("navDistanceMeters", navDistanceMeters.coerceAtLeast(0))
                    put("navHint", navHint.take(48))
                    put("navEtaMinutes", navEtaMinutes.coerceAtLeast(0))
                    if (navMilestone.isNotBlank()) put("navMilestone", navMilestone.take(16))
                }
                put("ts", timestamp)
            }.toString()
        }

        /**
         * Gói JSON nén (khóa 2 ký tự, bỏ trường mặc định/rỗng) giúp giảm đáng kể
         * dung lượng gói tin truyền qua BLE / cầu nối và tiết kiệm pin trên Mi Band 9.
         */
        fun toCompactJsonString(): String {
            return JSONObject().apply {
                put("v", PROTOCOL_VERSION)
                put("t", "S")
                put("lv", level.coerceAtLeast(1))
                put("xp", kotlin.math.round(totalExp.coerceAtLeast(0f)).toInt())
                put("xg", kotlin.math.round(expGoal.coerceAtLeast(1f)).toInt())
                put("pa", path.take(1))
                put("xm", kotlin.math.round(expMultiplier.coerceIn(0.1f, 20f) * 100.0) / 100.0)
                if (steps > 0) put("st", steps)
                if (heartRate > 0) put("hr", heartRate.coerceIn(0, MAX_HEART_RATE))
                if (spo2 > 0) put("o2", spo2.coerceIn(0, 100))
                if (standingLinhDia.isNotBlank()) put("ld", standingLinhDia.take(28))
                if (breakthroughReady) put("br", 1)
                if (navTarget.isNotBlank()) {
                    put("nt", navTarget.take(28))
                    if (navArrow.isNotBlank()) put("na", navArrow.take(2))
                    put("nd", navDistanceMeters.coerceAtLeast(0))
                    if (navEtaMinutes > 0) put("ne", navEtaMinutes)
                    if (navMilestone.isNotBlank()) put("nm", navMilestone.take(12))
                }
                put("ts", timestamp)
            }.toString()
        }

        /**
         * Băm nội dung ngữ nghĩa (bỏ qua timestamp) để tránh gửi lại gói tin trùng lặp.
         */
        fun contentSignature(): String {
            val raw = listOf(
                level,
                kotlin.math.round(totalExp).toInt(),
                kotlin.math.round(expGoal).toInt(),
                path,
                kotlin.math.round(expMultiplier * 100f).toInt(),
                steps,
                heartRate,
                spo2,
                standingLinhDia,
                breakthroughReady,
                navTarget,
                navArrow,
                navDistanceMeters,
                navMilestone
            ).joinToString("|")
            val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            return digest.take(8).joinToString("") { "%02x".format(it) }
        }
    }

    const val MIN_AUTO_PUSH_INTERVAL_MS = 3_000L

    fun shouldTransmit(
        previousSignature: String?,
        newSignature: String,
        lastSentMs: Long,
        nowMs: Long,
        minIntervalMs: Long = MIN_AUTO_PUSH_INTERVAL_MS,
        urgent: Boolean = false
    ): Boolean {
        if (urgent || previousSignature == null) return true
        if (previousSignature == newSignature) return false
        return (nowMs - lastSentMs) >= minIntervalMs
    }

    data class WatchReport(
        val deltaSteps: Int,
        val avgHeartRate: Int,
        val maxHeartRate: Int,
        val minHeartRate: Int,
        val spo2: Int,
        val meditationMinutes: Int,
        val breakthroughRequested: Boolean,
        val timestamp: Long,
        val source: String
    )

    sealed class ParseResult {
        data class Success(val report: WatchReport) : ParseResult()
        data class Error(val message: String) : ParseResult()
    }

    fun parseWatchReport(rawJson: String): ParseResult {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            return ParseResult.Error("Dữ liệu đồng bộ từ vòng đang trống.")
        }
        return try {
            val obj = JSONObject(trimmed)
            val type = obj.optString("type", TYPE_WATCH_REPORT)
            if (type == TYPE_SYNC_STATE || obj.optString("t") == "S") {
                return ParseResult.Error("Đây là gói SYNC_STATE (gửi từ app sang vòng). Nút 'Nhận từ vòng' chỉ nhận gói WATCH_REPORT từ Mi Band 9.")
            }
            if (type != TYPE_WATCH_REPORT) {
                return ParseResult.Error("Sai loại gói tin (cần $TYPE_WATCH_REPORT, nhận $type).")
            }

            val deltaSteps = obj.optInt("deltaSteps", 0).coerceIn(0, MAX_DELTA_STEPS)
            val avgHr = obj.optInt("avgHr", obj.optInt("heartRate", 0)).coerceIn(0, MAX_HEART_RATE)
            val maxHr = obj.optInt("maxHr", avgHr).coerceIn(0, MAX_HEART_RATE)
            val minHr = obj.optInt("minHr", avgHr).coerceIn(0, MAX_HEART_RATE)
            val spo2 = obj.optInt("spo2", 0).coerceIn(0, 100)
            val meditationMinutes = obj.optInt("meditationMinutes", 0).coerceIn(0, MAX_MEDITATION_MINUTES)
            val breakthroughRequested = obj.optBoolean("breakthroughRequested", false)
            val ts = obj.optLong("ts", System.currentTimeMillis()).coerceAtLeast(0L)
            val source = obj.optString("source", "miband9-vela").take(32)

            if (deltaSteps == 0 && meditationMinutes == 0 && avgHr == 0 && spo2 == 0 && !breakthroughRequested) {
                return ParseResult.Error("Gói tin chưa có chỉ số mới để cộng vào tu vi.")
            }

            ParseResult.Success(
                WatchReport(
                    deltaSteps = deltaSteps,
                    avgHeartRate = avgHr,
                    maxHeartRate = maxHr,
                    minHeartRate = minHr,
                    spo2 = spo2,
                    meditationMinutes = meditationMinutes,
                    breakthroughRequested = breakthroughRequested,
                    timestamp = ts,
                    source = source
                )
            )
        } catch (_: Exception) {
            ParseResult.Error("JSON không hợp lệ. Hãy kiểm tra lại gói tin xuất từ Mi Band 9.")
        }
    }

    fun getOrCreateBridgeToken(prefs: SharedPreferences): String {
        val existing = prefs.getString(PREF_BRIDGE_TOKEN, null)
        if (!existing.isNullOrBlank()) return existing
        return regenerateBridgeToken(prefs)
    }

    fun regenerateBridgeToken(prefs: SharedPreferences): String {
        val bytes = ByteArray(TOKEN_BYTES)
        SecureRandom().nextBytes(bytes)
        val token = bytes.joinToString("") { "%02x".format(it) }
        prefs.edit().putString(PREF_BRIDGE_TOKEN, token).apply()
        return token
    }

    fun verifyBridgeToken(expected: String?, provided: String?): Boolean {
        if (expected.isNullOrBlank() || provided.isNullOrBlank()) return false
        return MessageDigest.isEqual(
            expected.toByteArray(Charsets.UTF_8),
            provided.toByteArray(Charsets.UTF_8)
        )
    }
}
