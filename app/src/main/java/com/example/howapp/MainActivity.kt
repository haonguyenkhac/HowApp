package com.example.howapp

import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.health.connect.client.HealthConnectClient
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.work.*
import com.example.howapp.data.BleManager
import com.example.howapp.data.HealthManager
import com.example.howapp.data.SyncWorker
import com.example.howapp.ui.CultivationScreen
import com.example.howapp.ui.theme.BgDark
import com.example.howapp.viewmodel.CultivationViewModel
import com.example.howapp.gdx.LibGdxInitializer

class MainActivity : ComponentActivity() {
    private var healthConnectStatus: Int = HealthConnectClient.SDK_UNAVAILABLE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // --- NẠP THƯ VIỆN NATIVE ĐỒ HỌA (GIẢI QUYẾT CRASH ANDROID 14) ---
        LibGdxInitializer.load()
        
        // --- ẨN PHÍM ĐIỀU HƯỚNG VÀ THANH TRẠNG THÁI (IMMERSIVE MODE) ---
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).let { controller ->
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        healthConnectStatus = HealthConnectClient.getSdkStatus(this)
        val healthConnectClient = if (healthConnectStatus == HealthConnectClient.SDK_AVAILABLE) {
            HealthConnectClient.getOrCreate(this)
        } else null
        
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val bluetoothAdapter = bluetoothManager.adapter
        
        val sharedPrefs = getSharedPreferences("CultivationPrefs", Context.MODE_PRIVATE)
        val healthManager = HealthManager(healthConnectClient)
        val bleManager = BleManager(this, bluetoothAdapter)

        setupBackgroundSync()

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = BgDark) {
                    val viewModel: CultivationViewModel = viewModel(
                        factory = object : ViewModelProvider.Factory {
                            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                                return CultivationViewModel(sharedPrefs, healthManager, bleManager) as T
                            }
                        }
                    )
                    CultivationScreen(viewModel, healthConnectStatus)
                }
            }
        }
    }

    private fun setupBackgroundSync() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val syncRequest = PeriodicWorkRequestBuilder<SyncWorker>(15, java.util.concurrent.TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "CultivationSync",
            ExistingPeriodicWorkPolicy.KEEP,
            syncRequest
        )
        Log.d("MainActivity", "Đã đăng ký đồng bộ ngầm định kỳ 15 phút")
    }
}
