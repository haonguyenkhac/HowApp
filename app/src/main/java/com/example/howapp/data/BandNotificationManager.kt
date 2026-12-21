package com.example.howapp.data

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.howapp.MainActivity
import com.example.howapp.R
import com.example.howapp.data.map.EncounterType
import com.example.howapp.data.map.LinhDiaPoiEntity
import com.example.howapp.data.map.MonsterDefinition
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Đẩy thông báo game (yêu thú/kỳ ngộ GPS gần, bước vào linh địa, sẵn sàng độ kiếp, chỉ dẫn Truy Tung)
 * qua NotificationManager chuẩn của Android để Mi Fitness chuyển tiếp và rung trên Mi Band 9 Quốc tế.
 *
 * Lưu ý tương thích Mi Fitness:
 * - Dùng CATEGORY_MESSAGE thay vì CATEGORY_NAVIGATION (Mi Fitness thường lọc bỏ CATEGORY_NAVIGATION).
 * - Đổi notificationId mới mỗi khi cần rung cảnh báo để Mi Fitness không coi là bản cập nhật trùng lặp.
 * - Dùng icon đơn sắc trong suốt (ic_notif_band) để hiển thị rõ trên thanh trạng thái và mặt vòng.
 */
object BandNotificationManager {
    const val CHANNEL_GPS_ALERTS = "howapp_band_gps_alerts"
    const val CHANNEL_CULTIVATION = "howapp_band_cultivation"
    const val CHANNEL_GNAVI_NAVIGATION = "howapp_band_gnavi_nav"
    const val EXTRA_OPEN_TAB = "extra_open_tab"
    const val TAB_CULTIVATION = 0
    const val TAB_MAP = 5

    sealed class SendResult {
        data object Sent : SendResult()
        data object DisabledInApp : SendResult()
        data object MissingPermission : SendResult()
        data object BlockedBySystem : SendResult()
        data object ChannelMuted : SendResult()
    }

    private const val PREFS_NAME = "CultivationPrefs"
    private const val COOLDOWN_MS = 10 * 60 * 1000L
    private const val MAX_TRACKED_KEYS = 200
    private const val NOTIF_ID_GPS_BASE = 4100
    private const val NOTIF_ID_LINH_DIA = 4200
    private const val NOTIF_ID_BREAKTHROUGH = 4300
    private const val NOTIF_ID_TEST_BASE = 4390
    private const val NOTIF_ID_TEST_COUNT = 8
    private const val NOTIF_ID_GNAVI_NAV_BASE = 4410
    private const val NOTIF_ID_GNAVI_NAV_COUNT = 16

    private val recentAlertTimestamps = ConcurrentHashMap<String, Long>()
    private val gnaviNavSeq = AtomicInteger(0)
    private val testAlertSeq = AtomicInteger(0)
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    @Volatile
    private var currentGnaviNavId = NOTIF_ID_GNAVI_NAV_BASE

    @Volatile
    private var currentTestAlertId = NOTIF_ID_TEST_BASE

    @Volatile
    private var pendingDelayedTestRunnable: Runnable? = null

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
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val cultChannel = NotificationChannel(
                CHANNEL_CULTIVATION,
                context.getString(R.string.notif_channel_band_cultivation_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_channel_band_cultivation_desc)
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val gnaviChannel = NotificationChannel(
                CHANNEL_GNAVI_NAVIGATION,
                context.getString(R.string.notif_channel_gnavi_nav_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_gnavi_nav_desc)
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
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

    /**
     * Kiểm tra thực tế trạng thái quyền, công tắc thông báo toàn app và mức ưu tiên của kênh
     * để báo chính xác nguyên nhân nếu thông báo không thể gửi lên Mi Band 9.
     */
    fun diagnoseChannel(context: Context, channelId: String): SendResult {
        if (!hasNotificationPermission(context)) return SendResult.MissingPermission
        val notificationsEnabled = runCatching {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }.getOrDefault(true)
        if (!notificationsEnabled) return SendResult.BlockedBySystem
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ensureChannels(context)
            val importance = runCatching {
                context.getSystemService(NotificationManager::class.java)
                    ?.getNotificationChannel(channelId)
                    ?.importance
            }.getOrNull()
            if (importance == NotificationManager.IMPORTANCE_NONE) {
                return SendResult.ChannelMuted
            }
        }
        return SendResult.Sent
    }

    fun notifyNearbyEncounter(
        context: Context,
        spawnId: String,
        monster: MonsterDefinition,
        distanceMeters: Int
    ) {
        if (!canPost(context, CHANNEL_GPS_ALERTS) || !shouldEmit("spawn:$spawnId")) return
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
            targetTab = TAB_MAP,
            category = NotificationCompat.CATEGORY_MESSAGE,
            priority = NotificationCompat.PRIORITY_HIGH
        )
    }

    fun notifyEnterLinhDia(context: Context, poi: LinhDiaPoiEntity) {
        if (!canPost(context, CHANNEL_GPS_ALERTS) || !shouldEmit("poi:${poi.osmId}")) return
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
            targetTab = TAB_MAP,
            category = NotificationCompat.CATEGORY_MESSAGE,
            priority = NotificationCompat.PRIORITY_HIGH
        )
    }

    fun notifyBreakthroughReady(context: Context, realmName: String, level: Int) {
        if (!canPost(context, CHANNEL_CULTIVATION) || !shouldEmit("breakthrough:$level")) return
        post(
            context = context,
            channelId = CHANNEL_CULTIVATION,
            notificationId = NOTIF_ID_BREAKTHROUGH,
            title = "⚡ Thiên Kiếp Sắp Giáng",
            body = "Tu vi viên mãn ($realmName). Mở HowAPP để Độ Kiếp đột phá!",
            targetTab = TAB_CULTIVATION,
            category = NotificationCompat.CATEGORY_MESSAGE,
            priority = NotificationCompat.PRIORITY_DEFAULT
        )
    }

    fun sendTestAlert(context: Context, realmName: String, steps: Int): Boolean {
        if (diagnoseChannel(context, CHANNEL_GPS_ALERTS) !is SendResult.Sent) return false
        val newId = rotateTestAlertId(context)
        return post(
            context = context,
            channelId = CHANNEL_GPS_ALERTS,
            notificationId = newId,
            title = "HowAPP • Mi Band 9",
            body = "Kết nối thông báo sẵn sàng! $realmName • $steps bước hôm nay.",
            targetTab = TAB_CULTIVATION,
            onlyAlertOnce = false,
            category = NotificationCompat.CATEGORY_MESSAGE,
            priority = NotificationCompat.PRIORITY_HIGH
        )
    }

    fun sendGnaviTestNavigation(context: Context, bandName: String): Boolean {
        return sendGnaviTestNavigationDetailed(context, bandName) is SendResult.Sent
    }

    fun sendGnaviTestNavigationDetailed(context: Context, bandName: String): SendResult {
        val status = diagnoseChannel(context, CHANNEL_GNAVI_NAVIGATION)
        if (status !is SendResult.Sent) return status
        val deviceLabel = bandName.ifBlank { "Mi Band 9" }
        val newId = rotateGnaviNavId(context)
        val posted = post(
            context = context,
            channelId = CHANNEL_GNAVI_NAVIGATION,
            notificationId = newId,
            title = "↗ 45m • Linh Tuyền Cổ Tự",
            body = "Đi thẳng hướng Đông Bắc (~1 phút) • Thử gửi qua Mi Fitness tới $deviceLabel.",
            targetTab = TAB_MAP,
            onlyAlertOnce = false,
            category = NotificationCompat.CATEGORY_MESSAGE,
            priority = NotificationCompat.PRIORITY_HIGH
        )
        return if (posted) SendResult.Sent else SendResult.BlockedBySystem
    }

    /**
     * Gửi thông báo kiểm tra rung (hai nhịp rõ ràng) qua Mi Fitness để người dùng
     * phân biệt dễ dàng với cảnh báo dẫn đường thông thường.
     */
    fun sendVibrationAlertCheck(context: Context, bandName: String): SendResult {
        val status = diagnoseChannel(context, CHANNEL_GPS_ALERTS)
        if (status !is SendResult.Sent) return status
        val label = bandName.ifBlank { "Mi Band 9" }
        val newId = rotateTestAlertId(context)
        val posted = post(
            context = context,
            channelId = CHANNEL_GPS_ALERTS,
            notificationId = newId,
            title = "⚡ Kiểm tra rung • $label",
            body = "Nếu vòng rung 2 nhịp, Mi Fitness đang chuyển tiếp tốt từ HowAPP!",
            targetTab = TAB_CULTIVATION,
            onlyAlertOnce = false,
            category = NotificationCompat.CATEGORY_MESSAGE,
            priority = NotificationCompat.PRIORITY_HIGH,
            vibrationPattern = longArrayOf(0L, 220L, 120L, 220L)
        )
        return if (posted) SendResult.Sent else SendResult.BlockedBySystem
    }

    /**
     * Hẹn giờ gửi thử sau vài giây để người dùng kịp khóa màn hình điện thoại
     * (tránh bị Mi Fitness chặn bởi tùy chọn mặc định "Chỉ thông báo khi tắt màn hình").
     */
    fun sendGnaviTestNavigationDelayed(
        context: Context,
        bandName: String,
        delayMs: Long = 4_000L,
        onResult: ((SendResult) -> Unit)? = null
    ) {
        val appContext = context.applicationContext
        pendingDelayedTestRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            pendingDelayedTestRunnable = null
            val result = sendGnaviTestNavigationDetailed(appContext, bandName)
            onResult?.invoke(result)
        }
        pendingDelayedTestRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    /**
     * Đẩy chỉ dẫn mũi tên + khoảng cách kiểu Gnavi lên Mi Band 9 qua Mi Fitness.
     * - Dùng CATEGORY_MESSAGE + setOngoing(false) để Mi Fitness không lọc bỏ thông báo.
     * - Khi vibrate = true (mốc khoảng cách mới), đổi notificationId để Mi Fitness rung và đẩy bản mới.
     */
    fun updateGnaviNavigation(context: Context, nav: GnaviNavigationTracker.NavUpdate, vibrate: Boolean) {
        if (!canPost(context, CHANNEL_GNAVI_NAVIGATION)) return
        val notifId = if (vibrate) rotateGnaviNavId(context) else currentGnaviNavId
        post(
            context = context,
            channelId = CHANNEL_GNAVI_NAVIGATION,
            notificationId = notifId,
            title = nav.notificationTitle(),
            body = nav.notificationBody(),
            targetTab = TAB_MAP,
            onlyAlertOnce = !vibrate,
            category = NotificationCompat.CATEGORY_MESSAGE,
            priority = NotificationCompat.PRIORITY_HIGH
        )
    }

    fun clearGnaviNavigation(context: Context) {
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            for (offset in 0 until NOTIF_ID_GNAVI_NAV_COUNT) {
                manager.cancel(NOTIF_ID_GNAVI_NAV_BASE + offset)
            }
        }
    }

    private fun rotateGnaviNavId(context: Context): Int {
        val previousId = currentGnaviNavId
        val nextId = NOTIF_ID_GNAVI_NAV_BASE + (gnaviNavSeq.incrementAndGet() and Int.MAX_VALUE) % NOTIF_ID_GNAVI_NAV_COUNT
        currentGnaviNavId = nextId
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.cancel(previousId)
        }
        return nextId
    }

    private fun rotateTestAlertId(context: Context): Int {
        val previousId = currentTestAlertId
        val nextId = NOTIF_ID_TEST_BASE + (testAlertSeq.incrementAndGet() and Int.MAX_VALUE) % NOTIF_ID_TEST_COUNT
        currentTestAlertId = nextId
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.cancel(previousId)
        }
        return nextId
    }

    private fun canPost(context: Context, channelId: String): Boolean {
        return isEnabled(context) && diagnoseChannel(context, channelId) is SendResult.Sent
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
        category: String = NotificationCompat.CATEGORY_MESSAGE,
        priority: Int = NotificationCompat.PRIORITY_HIGH,
        vibrationPattern: LongArray? = null
    ): Boolean {
        return runCatching {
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
            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notif_band)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setCategory(category)
                .setPriority(priority)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOnlyAlertOnce(onlyAlertOnce)
                .setOngoing(false)
                .setAutoCancel(true)
                .setWhen(System.currentTimeMillis())
                .setShowWhen(true)
                .setContentIntent(pendingIntent)

            if (!onlyAlertOnce) {
                if (vibrationPattern != null) {
                    builder.setVibrate(vibrationPattern)
                } else {
                    builder.setDefaults(NotificationCompat.DEFAULT_VIBRATE or NotificationCompat.DEFAULT_LIGHTS)
                }
            }

            val manager = context.getSystemService(NotificationManager::class.java) ?: return@runCatching false
            manager.notify(notificationId, builder.build())
            true
        }.getOrDefault(false)
    }
}
