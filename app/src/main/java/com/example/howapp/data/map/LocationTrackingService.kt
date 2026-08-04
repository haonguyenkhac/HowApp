package com.example.howapp.data.map

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import android.os.IBinder
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import com.example.howapp.MainActivity
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Foreground location service với hai chế độ:
 *
 * - [TrackingMode.ECO]: balanced-power, 30–45s. Dùng khi người chơi không mở bản đồ —
 *   đủ để biết đại khái đang ở đâu mà không ngốn pin.
 * - [TrackingMode.PRECISE]: high-accuracy, 1s. Bật khi tab Bản Đồ đang mở, vì tầm thu
 *   phục chỉ 50m nên sai số ~100m của chế độ ECO là không dùng được.
 *
 * Chỉ đổi chế độ theo vòng đời màn hình bản đồ, không bật PRECISE vĩnh viễn.
 */
class LocationTrackingService : Service() {

    enum class TrackingMode { ECO, PRECISE }

    companion object {
        const val ACTION_START = "com.example.howapp.action.START_LOCATION_TRACKING"
        const val ACTION_STOP = "com.example.howapp.action.STOP_LOCATION_TRACKING"
        const val ACTION_SET_MODE = "com.example.howapp.action.SET_TRACKING_MODE"
        const val EXTRA_MODE = "tracking_mode"
        private const val CHANNEL_ID = "location_tracking_channel"
        private const val NOTIFICATION_ID = 1001

        // Cập nhật mỗi giây, và chấp nhận bản fix sớm nhất là 500ms — đủ mượt để nội suy
        // vị trí trên bản đồ giống Google Maps mà vẫn không bắt GPS chạy hết công suất.
        private const val PRECISE_INTERVAL_MS = 1_000L
        private const val PRECISE_MIN_INTERVAL_MS = 500L
        private const val ECO_INTERVAL_MS = 45_000L
        private const val ECO_MIN_INTERVAL_MS = 30_000L

        private val _currentLocation = MutableStateFlow<Location?>(null)
        val currentLocation: StateFlow<Location?> = _currentLocation.asStateFlow()

        private val _trackingMode = MutableStateFlow(TrackingMode.ECO)
        val trackingMode: StateFlow<TrackingMode> = _trackingMode.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, LocationTrackingService::class.java).setAction(ACTION_START)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, LocationTrackingService::class.java).setAction(ACTION_STOP))
        }

        /** Gọi khi màn hình bản đồ mở (PRECISE) hoặc đóng (ECO). */
        fun setMode(context: Context, mode: TrackingMode) {
            if (_trackingMode.value == mode) return
            val intent = Intent(context, LocationTrackingService::class.java)
                .setAction(ACTION_SET_MODE)
                .putExtra(EXTRA_MODE, mode.name)
            context.startForegroundService(intent)
        }
    }

    private lateinit var fusedClient: FusedLocationProviderClient
    private var callback: LocationCallback? = null

    override fun onCreate() {
        super.onCreate()
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopTracking()
                stopSelf()
            }
            ACTION_SET_MODE -> {
                val mode = intent.getStringExtra(EXTRA_MODE)
                    ?.let { runCatching { TrackingMode.valueOf(it) }.getOrNull() }
                    ?: TrackingMode.ECO
                _trackingMode.value = mode
                startTracking()
            }
            else -> startTracking()
        }
        return START_STICKY
    }

    private fun startTracking() {
        startForeground(NOTIFICATION_ID, buildNotification())

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            stopSelf()
            return
        }

        // Đăng ký lại từ đầu để đổi chế độ có hiệu lực ngay.
        stopTracking()

        val request = when (_trackingMode.value) {
            TrackingMode.PRECISE ->
                LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, PRECISE_INTERVAL_MS)
                    .setMinUpdateIntervalMillis(PRECISE_MIN_INTERVAL_MS)
                    .setMinUpdateDistanceMeters(0f)
                    .setWaitForAccurateLocation(false)
                    .build()

            TrackingMode.ECO ->
                LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, ECO_INTERVAL_MS)
                    .setMinUpdateIntervalMillis(ECO_MIN_INTERVAL_MS)
                    .build()
        }

        val locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { _currentLocation.value = it }
            }
        }
        callback = locationCallback
        fusedClient.requestLocationUpdates(request, locationCallback, mainLooper)
    }

    private fun stopTracking() {
        callback?.let { fusedClient.removeLocationUpdates(it) }
        callback = null
    }

    override fun onDestroy() {
        stopTracking()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Dò Tìm Linh Khí",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Đang truy tung linh khí xung quanh...")
            .setContentText("Đạo Hữu sẽ được thông báo khi có yêu thú/kỳ ngộ xuất hiện gần đây.")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .build()
    }
}
