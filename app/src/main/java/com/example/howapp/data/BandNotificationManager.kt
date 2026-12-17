package com.example.howapp.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.howapp.MainActivity
import com.example.howapp.R
import com.example.howapp.data.map.EncounterType
import com.example.howapp.data.map.LinhDiaPoiEntity
import com.example.howapp.data.map.MonsterDefinition
import java.util.concurrent.ConcurrentHashMap

/**
 * Đẩy thông báo game (yêu thú/kỳ ngộ GPS gần, bước vào linh địa, sẵn sàng độ kiếp)
 * qua NotificationManager chuẩn của Android để Mi Fitness / Notify for Xiaomi chuyển tiếp
 * và rung trực tiếp trên Mi Band 9 Quốc tế.
 */
object BandNotificationManager {
    const val CHANNEL_GPS_ALERTS = "howapp_band_gps_alerts"
    const val CHANNEL_CULTIVATION = "howapp_band_cultivation"
    const val CHANNEL_GNAVI_NAVIGATION = "howapp_band_gnavi_nav"
    const val EXTRA_OPEN_TAB = "extra_open_tab"
    const val TAB_CULTIVATION = 0
    const val TAB_MAP = 5

    private const val PREFS_NAME = "CultivationPrefs"
    private const val COOLDOWN_MS = 10 * 60 * 1000L
    private const val MAX_TRACKED_KEYS = 200
    private const val NOTIF_ID_GPS_BASE = 4100
    private const val NOTIF_ID_LINH_DIA = 4200
    private const val NOTIF_ID_BREAKTHROUGH = 4300
    private const val NOTIF_ID_TEST = 4399
    private const val NOTIF_ID_GNAVI_NAV = 4401

    private val recentAlertTimestamps = ConcurrentHashMap<String, Long>()

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val gpsChannel = NotificationChannel(
                CHANNEL_GPS_ALERTS,
                context.getString(R.string.notif_channel_band_gps_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_band_gps_desc)
                enableVibration(true)
            }
            val cultChannel = NotificationChannel(
                CHANNEL_CULTIVATION,
                context.getString(R.string.notif_channel_band_cultivation_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_channel_band_cultivation_desc)
                enableVibration(true)
            }
            val gnaviChannel = NotificationChannel(
                CHANNEL_GNAVI_NAVIGATION,
                context.getString(R.string.notif_channel_gnavi_nav_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_gnavi_nav_desc)
                enableVibration(true)
            }
            manager.createNotificationChannel(gpsChannel)
            manager.createNotificationChannel(cultChannel)
            manager.createNotificationChannel(gnaviChannel)
        }
    }

    fun isEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(WatchSyncProtocol.PREF_ALERTS_ENABLED, true)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun notifyNearbyEncounter(
        context: Context,
        spawnId: String,
        monster: MonsterDefinition,
        distanceMeters: Int
    ) {
        if (!canPost(context) || !shouldEmit("spawn:$spawnId")) return
        val label = when (monster.type) {
            EncounterType.YEU_THU -> "Yêu Thú xuất hiện"
            EncounterType.LINH_THU -> "Linh Thú lân cận"
            EncounterType.KY_NGO -> "Kỳ Ngộ khai mở"
            EncounterType.BI_CANH -> "Bí Cảnh hiển lộ"
        }
        val title = "${monster.emoji} $label"
        val body = "${monster.displayName} cách ${distanceMeters.coerceAtLeast(1)}m • Mở bản đồ để tương tác"
        post(
            context = context,
            channelId = CHANNEL_GPS_ALERTS,
            notificationId = NOTIF_ID_GPS_BASE + (spawnId.hashCode() and 0x3F),
            title = title,
            body = body,
            targetTab = TAB_MAP
        )
    }

    fun notifyEnterLinhDia(context: Context, poi: LinhDiaPoiEntity) {
        if (!canPost(context) || !shouldEmit("poi:${poi.osmId}")) return
        val type = poi.type
        val displayName = poi.realName?.takeIf { it.isNotBlank() } ?: type?.displayName ?: "Linh Địa"
        val bonusPercent = (((type?.cultivationBonus ?: 1f) - 1f) * 100).toInt()
        val emoji = type?.emoji ?: "⛩️"
        val title = "$emoji Bước vào Linh Địa"
        val body = if (bonusPercent > 0) {
            "$displayName • Tụ khí +$bonusPercent% EXP"
        } else {
            "$displayName • Linh khí quanh đây đang hội tụ"
        }
        post(
            context = context,
            channelId = CHANNEL_GPS_ALERTS,
            notificationId = NOTIF_ID_LINH_DIA,
            title = title,
            body = body,
            targetTab = TAB_MAP
        )
    }

    fun notifyBreakthroughReady(context: Context, realmName: String, level: Int) {
        if (!canPost(context) || !shouldEmit("breakthrough:$level")) return
        post(
            context = context,
            channelId = CHANNEL_CULTIVATION,
            notificationId = NOTIF_ID_BREAKTHROUGH,
            title = "⚡ Thiên Kiếp Sắp Giáng",
            body = "Tu vi viên mãn ($realmName). Mở HowAPP để Độ Kiếp đột phá!",
            targetTab = TAB_CULTIVATION
        )
    }

    fun sendTestAlert(context: Context, realmName: String, steps: Int): Boolean {
        if (!hasNotificationPermission(context)) return false
        post(
            context = context,
            channelId = CHANNEL_GPS_ALERTS,
            notificationId = NOTIF_ID_TEST,
            title = "HowAPP • Mi Band 9",
            body = "Kết nối thông báo sẵn sàng! $realmName • $steps bước hôm nay.",
            targetTab = TAB_CULTIVATION
        )
        return true
    }

    fun sendGnaviTestNavigation(context: Context, bandName: String): Boolean {
        if (!hasNotificationPermission(context)) return false
        val deviceLabel = bandName.ifBlank { "Mi Band 9" }
        post(
            context = context,
            channelId = CHANNEL_GNAVI_NAVIGATION,
            notificationId = NOTIF_ID_GNAVI_NAV,
            title = "↗ 45m • ⛩️ Linh Tuyền Cổ Tự",
            body = "Đi thẳng hướng Đông Bắc (~1 phút) • Cầu nối $deviceLabel đã thông.",
            targetTab = TAB_MAP,
            onlyAlertOnce = false,
            category = NotificationCompat.CATEGORY_NAVIGATION
        )
        return true
    }

    /**
     * Đẩy chỉ dẫn mũi tên + khoảng cách kiểu Gnavi lên Mi Band 9 qua Mi Fitness.
     * Đặt setOngoing(false) để Mi Fitness không lọc bỏ thông báo và luôn hiển thị lên mặt vòng.
     */
    fun updateGnaviNavigation(context: Context, nav: GnaviNavigationTracker.NavUpdate, vibrate: Boolean) {
        if (!canPost(context)) return
        post(
            context = context,
            channelId = CHANNEL_GNAVI_NAVIGATION,
            notificationId = NOTIF_ID_GNAVI_NAV,
            title = nav.notificationTitle(),
            body = nav.notificationBody(),
            targetTab = TAB_MAP,
            onlyAlertOnce = !vibrate,
            category = NotificationCompat.CATEGORY_NAVIGATION
        )
    }

    fun clearGnaviNavigation(context: Context) {
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.cancel(NOTIF_ID_GNAVI_NAV)
        }
    }

    private fun canPost(context: Context): Boolean {
        return isEnabled(context) && hasNotificationPermission(context)
    }

    private fun shouldEmit(key: String): Boolean {
        val now = System.currentTimeMillis()
        val last = recentAlertTimestamps[key]
        if (last != null && now - last < COOLDOWN_MS) return false
        if (recentAlertTimestamps.size >= MAX_TRACKED_KEYS) {
            recentAlertTimestamps.entries.removeIf { now - it.value >= COOLDOWN_MS }
        }
        recentAlertTimestamps[key] = now
        return true
    }

    private fun post(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String,
        targetTab: Int,
        onlyAlertOnce: Boolean = false,
        category: String = NotificationCompat.CATEGORY_EVENT
    ) {
        runCatching {
            ensureChannels(context)
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_TAB, targetTab)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                targetTab,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setCategory(category)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOnlyAlertOnce(onlyAlertOnce)
                .setOngoing(false)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.notify(notificationId, notification)
        }
    }
}
