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
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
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

        // Tối ưu pin: chỉ cập nhật GPS khi di chuyển đủ khoảng cách hoặc hết chu kỳ.
        private const val PRECISE_INTERVAL_MS = 2_000L
        private const val PRECISE_MIN_INTERVAL_MS = 1_000L
        private const val PRECISE_MIN_DISTANCE_M = 2f
        private const val ECO_INTERVAL_MS = 60_000L
        private const val ECO_MIN_INTERVAL_MS = 45_000L
        private const val ECO_MIN_DISTANCE_M = 15f

        private val _currentLocation = MutableStateFlow<Location?>(null)
        val currentLocation: StateFlow<Location?> = _currentLocation.asStateFlow()

        private val _trackingMode = MutableStateFlow(TrackingMode.ECO)
        val trackingMode: StateFlow<TrackingMode> = _trackingMode.asStateFlow()

        private fun hasLocationPermission(context: Context): Boolean {
            return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }

        fun start(context: Context) {
            if (!hasLocationPermission(context)) return
            val intent = Intent(context, LocationTrackingService::class.java).setAction(ACTION_START)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                Log.w("LocationTrackingService", "Cannot start foreground location service: ${e.message}")
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, LocationTrackingService::class.java))
            } catch (e: Exception) {
                Log.w("LocationTrackingService", "Cannot stop location service: ${e.message}")
            }
        }

        /** Gọi khi màn hình bản đồ mở (PRECISE) hoặc đóng (ECO). */
        fun setMode(context: Context, mode: TrackingMode) {
            if (_trackingMode.value == mode) return
            if (!hasLocationPermission(context)) {
                stop(context)
                return
            }
            val intent = Intent(context, LocationTrackingService::class.java)
                .setAction(ACTION_SET_MODE)
                .putExtra(EXTRA_MODE, mode.name)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                Log.w("LocationTrackingService", "Cannot update location service mode: ${e.message}")
            }
        }
    }

    private lateinit var fusedClient: FusedLocationProviderClient
    private var callback: LocationCallback? = null
    private var activeMode: TrackingMode? = null

    override fun onCreate() {
        super.onCreate()
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return when (intent?.action) {
            ACTION_STOP -> {
                stopTracking()
                stopSelf()
                START_NOT_STICKY
            }
            ACTION_SET_MODE -> {
                val mode = intent.getStringExtra(EXTRA_MODE)
                    ?.let { runCatching { TrackingMode.valueOf(it) }.getOrNull() }
                    ?: TrackingMode.ECO
                _trackingMode.value = mode
                if (startTracking()) START_STICKY else START_NOT_STICKY
            }
            else -> if (startTracking()) START_STICKY else START_NOT_STICKY
        }
    }

    private fun startTracking(): Boolean {
        val hasFine = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val hasCoarse = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) {
            stopSelf()
            return false
        }

        val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else 0
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), fgType)
        } catch (e: Exception) {
            Log.w("LocationTrackingService", "startForeground failed: ${e.message}")
            stopSelf()
            return false
        }

        val desiredMode = _trackingMode.value
        if (callback != null && activeMode == desiredMode) {
            return true
        }

        // Đăng ký lại từ đầu để đổi chế độ có hiệu lực ngay.
        stopTracking()

        val request = when (desiredMode) {
            TrackingMode.PRECISE ->
                LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, PRECISE_INTERVAL_MS)
                    .setMinUpdateIntervalMillis(PRECISE_MIN_INTERVAL_MS)
                    .setMinUpdateDistanceMeters(PRECISE_MIN_DISTANCE_M)
                    .setWaitForAccurateLocation(false)
                    .build()

            TrackingMode.ECO ->
                LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, ECO_INTERVAL_MS)
                    .setMinUpdateIntervalMillis(ECO_MIN_INTERVAL_MS)
                    .setMinUpdateDistanceMeters(ECO_MIN_DISTANCE_M)
                    .build()
        }

        val locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { _currentLocation.value = it }
            }
        }
        callback = locationCallback
        activeMode = desiredMode
        try {
            fusedClient.requestLocationUpdates(request, locationCallback, mainLooper)
        } catch (e: SecurityException) {
            Log.w("LocationTrackingService", "Missing permission for requestLocationUpdates", e)
            stopTracking()
            stopSelf()
            return false
        } catch (e: Exception) {
            Log.w("LocationTrackingService", "Failed requestLocationUpdates: ${e.message}")
        }
        return true
    }

    private fun stopTracking() {
        callback?.let { cb ->
            runCatching { fusedClient.removeLocationUpdates(cb) }
        }
        callback = null
        activeMode = null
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
            manager?.createNotificationChannel(channel)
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
