package com.example.howapp.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.howapp.ui.theme.BgDark
import com.example.howapp.ui.theme.GoldTien
import com.example.howapp.viewmodel.MapViewModel

@Composable
fun LocationPermissionGate(mapViewModel: MapViewModel, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapUiState by mapViewModel.uiState.collectAsState()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                mapViewModel.refreshPermissionState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val fineLocationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        mapViewModel.onFineLocationPermissionResult(results[Manifest.permission.ACCESS_FINE_LOCATION] == true)
    }

    val backgroundLocationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        mapViewModel.onBackgroundLocationPermissionResult(granted)
    }

    when {
        !mapUiState.hasFineLocationPermission -> {
            PermissionRationaleCard(
                title = "Mở Thiên Nhãn (Vị Trí)",
                body = "Cần quyền vị trí để dò tìm yêu thú, linh thú, kỳ ngộ quanh Đạo Hữu trên bản đồ.",
                buttonLabel = "CẤP QUYỀN",
                onClick = {
                    val perms = mutableListOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                    if (Build.VERSION.SDK_INT >= 33) perms.add(Manifest.permission.POST_NOTIFICATIONS)
                    runCatching { fineLocationLauncher.launch(perms.toTypedArray()) }
                }
            )
        }
        !mapUiState.hasBackgroundLocationPermission && Build.VERSION.SDK_INT >= 29 -> {
            PermissionRationaleCard(
                title = "Cảm Ứng Linh Khí Nền",
                body = "Cho phép ứng dụng chạy nền để không bỏ lỡ yêu thú/kỳ ngộ xuất hiện khi tắt màn hình. Một số thiết bị yêu cầu cấp quyền này trực tiếp trong Cài Đặt hệ thống.",
                buttonLabel = "CẤP QUYỀN NỀN",
                secondaryLabel = "MỞ CÀI ĐẶT HỆ THỐNG",
                onClick = {
                    runCatching { backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) }
                },
                onSecondaryClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                        )
                    }
                }
            )
        }
        else -> content()
    }
}

@Composable
private fun PermissionRationaleCard(
    title: String,
    body: String,
    buttonLabel: String,
    onClick: () -> Unit,
    secondaryLabel: String? = null,
    onSecondaryClick: (() -> Unit)? = null
) {
    Box(Modifier.fillMaxSize().background(BgDark), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Default.LocationOn, null, tint = GoldTien, modifier = Modifier.height(64.dp))
            Text(title, color = GoldTien, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            Text(body, color = Color.Gray, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp, bottom = 24.dp))
            Button(
                onClick = onClick,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = GoldTien)
            ) {
                Text(buttonLabel, color = Color.Black, fontWeight = FontWeight.Bold)
            }
            if (secondaryLabel != null && onSecondaryClick != null) {
                TextButton(onClick = onSecondaryClick) {
                    Text(secondaryLabel, color = Color.Gray)
                }
            }
        }
    }
}
