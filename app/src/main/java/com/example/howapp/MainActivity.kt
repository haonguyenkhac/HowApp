package com.example.howapp

import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.health.connect.client.HealthConnectClient
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.work.*
import com.badlogic.gdx.backends.android.AndroidFragmentApplication
import com.example.howapp.data.BandNotificationManager
import com.example.howapp.data.BleManager
import com.example.howapp.data.HealthManager
import com.example.howapp.data.SyncWorker
import com.example.howapp.ui.CultivationScreen
import com.example.howapp.ui.theme.BgDark
import com.example.howapp.viewmodel.CultivationViewModel
import com.example.howapp.viewmodel.MapViewModel

class MainActivity : FragmentActivity(), AndroidFragmentApplication.Callbacks {
    private var healthConnectStatus: Int = HealthConnectClient.SDK_UNAVAILABLE
    private var pendingOpenTab by mutableStateOf<Int?>(null)

    override fun exit() {
        Log.d("MainActivity", "LibGDX exit requested")
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val tab = intent.getIntExtra(BandNotificationManager.EXTRA_OPEN_TAB, -1)
        if (tab >= 0) pendingOpenTab = tab
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        BandNotificationManager.ensureChannels(applicationContext)
        val initialTab = intent?.getIntExtra(BandNotificationManager.EXTRA_OPEN_TAB, -1) ?: -1
        if (initialTab >= 0) pendingOpenTab = initialTab

        // Nếu Activity được tạo lại từ state cũ, gỡ các GdxHostFragment mồ côi chưa có listener.
        if (savedInstanceState != null) {
            val staleFragments = supportFragmentManager.fragments.filterIsInstance<com.example.howapp.ui.GdxHostFragment>()
            if (staleFragments.isNotEmpty() && !supportFragmentManager.isStateSaved) {
                runCatching {
                    val tx = supportFragmentManager.beginTransaction()
                    staleFragments.forEach { tx.remove(it) }
                    tx.commitNowAllowingStateLoss()
                }
            }
        }

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.decorView.post {
            WindowInsetsControllerCompat(window, window.decorView).let { controller ->
                controller.hide(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }

        healthConnectStatus = runCatching { HealthConnectClient.getSdkStatus(this) }
            .getOrDefault(HealthConnectClient.SDK_UNAVAILABLE)
        val healthConnectClient = if (healthConnectStatus == HealthConnectClient.SDK_AVAILABLE) {
            runCatching { HealthConnectClient.getOrCreate(this) }.getOrNull()
        } else null

        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val bluetoothAdapter = bluetoothManager?.adapter

        val sharedPrefs = getSharedPreferences("CultivationPrefs", Context.MODE_PRIVATE)
        val healthManager = HealthManager(healthConnectClient)
        val bleManager = BleManager(applicationContext, bluetoothAdapter)

        setupBackgroundSync()

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = BgDark) {
                    CultivationAppEntry(
                        sharedPrefs = sharedPrefs,
                        healthManager = healthManager,
                        bleManager = bleManager,
                        healthConnectStatus = healthConnectStatus
                    )
                }
            }
        }
    }

    @Composable
    private fun CultivationAppEntry(
        sharedPrefs: android.content.SharedPreferences,
        healthManager: HealthManager,
        bleManager: BleManager,
        healthConnectStatus: Int
    ) {
        val context = LocalContext.current

        val viewModel: CultivationViewModel = viewModel(
            factory = object : ViewModelProvider.Factory {
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return CultivationViewModel(sharedPrefs, healthManager, bleManager) as T
                }
            }
        )
        val mapViewModel: MapViewModel = viewModel(
            factory = object : ViewModelProvider.Factory {
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val database = (context.applicationContext as HowApp).database
                    return MapViewModel(context.applicationContext, database.mapDao()) as T
                }
            }
        )
        LaunchedEffect(viewModel) {
            viewModel.attachAppContext(context.applicationContext)
        }
        val targetTab = pendingOpenTab
        LaunchedEffect(targetTab) {
            if (targetTab != null) {
                viewModel.setSelectedTab(targetTab)
                pendingOpenTab = null
            }
        }
        CultivationScreen(viewModel, mapViewModel, healthConnectStatus)
    }

    private fun requestIgnoreBatteryOptimizations() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                try {
                    startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = android.net.Uri.parse("package:$packageName")
                    })
                } catch (e: Exception) {
                    Log.w("MainActivity", "Cannot request ignore battery optimizations", e)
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
