package com.example.howapp.ui

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.howapp.R
import com.example.howapp.data.BandNotificationManager
import com.example.howapp.data.MiFitnessLogParser
import com.example.howapp.ui.theme.BgDark
import com.example.howapp.ui.theme.ChaosColor
import com.example.howapp.ui.theme.CyanEnergy
import com.example.howapp.ui.theme.GoldTien
import com.example.howapp.ui.theme.GreenLife
import com.example.howapp.ui.theme.RedBlood
import com.example.howapp.ui.theme.SurfaceDark
import com.example.howapp.viewmodel.CultivationUiState
import com.example.howapp.viewmodel.CultivationViewModel

private const val MI_FITNESS_PACKAGE = "com.xiaomi.wearable"

@Composable
fun GnaviConnectionPanel(
    uiState: CultivationUiState,
    viewModel: CultivationViewModel
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumeTick by remember { mutableIntStateOf(0) }
    var showGnaviWizard by remember { mutableStateOf(false) }

    val logPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                showGnaviWizard = false
                viewModel.importMiFitnessLog(context, uri)
            }
        }
    }

    val openLogPicker: () -> Unit = {
        runCatching {
            logPickerLauncher.launch(MiFitnessLogParser.buildLogPickerIntent())
        }.onFailure {
            Toast.makeText(context, "Không mở được trình chọn tệp.", Toast.LENGTH_SHORT).show()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeTick++
                viewModel.refreshBondedWearables()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val btConnectLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshBondedWearables()
        if (!granted) {
            Toast.makeText(context, "Cần quyền Thiết bị lân cận để nhận diện Mi Band đã ghép đôi.", Toast.LENGTH_SHORT).show()
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        resumeTick++
        if (granted) {
            BandNotificationManager.sendGnaviTestNavigation(context, uiState.gnaviBandName)
            Toast.makeText(context, "Đã gửi chỉ đường thử lên Mi Band 9.", Toast.LENGTH_SHORT).show()
        }
    }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { resumeTick++ }

    val notifGranted = remember(resumeTick) { BandNotificationManager.hasNotificationPermission(context) }
    val fineLocationGranted = remember(resumeTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
    val batteryUnrestricted = remember(resumeTick) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isIgnoringBatteryOptimizations(context.packageName) == true
    }
    val miFitnessInstalled = remember(resumeTick) {
        runCatching { context.packageManager.getLaunchIntentForPackage(MI_FITNESS_PACKAGE) != null }.getOrDefault(false)
    }
    val bandSelected = uiState.gnaviBandAddress.isNotBlank()
    val allReady = bandSelected && notifGranted && batteryUnrestricted && fineLocationGranted

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp),
        color = SurfaceDark,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (allReady) GreenLife.copy(alpha = 0.55f) else CyanEnergy.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Explore, contentDescription = null, tint = CyanEnergy, modifier = Modifier.size(18.dp))
                    Text(
                        text = stringResource(R.string.gnavi_card_title),
                        color = CyanEnergy,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (allReady) GreenLife.copy(alpha = 0.16f) else GoldTien.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (allReady) "SẴN SÀNG" else "CẦN THIẾT LẬP",
                        color = if (allReady) GreenLife else GoldTien,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.gnavi_card_desc),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                fontSize = 11.sp,
                lineHeight = 15.sp
            )

            Spacer(Modifier.height(10.dp))
            // --- Nhập nhật ký wearablelog từ Mi Fitness (kiểu Gnavi) ---
            val hasAuthKey = uiState.bleAuthKey.length >= 16
            val maskedAuth = remember(uiState.bleAuthKey) {
                val k = uiState.bleAuthKey
                if (k.length >= 12) "${k.take(4)}••••••••${k.takeLast(4)}" else k
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(BgDark.copy(alpha = 0.8f))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (hasAuthKey) Icons.Default.CheckCircle else Icons.Default.Key,
                        contentDescription = null,
                        tint = if (hasAuthKey) GreenLife else GoldTien,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (hasAuthKey) "Đã lấy Auth Key từ Mi Fitness" else "Lấy khóa từ nhật ký Mi Fitness (wearablelog)",
                            color = if (hasAuthKey) GreenLife else GoldTien,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when {
                                uiState.isImportingGnaviLog -> "Đang giải nén và tìm Auth Key / MAC..."
                                hasAuthKey && uiState.gnaviLogFileName.isNotBlank() ->
                                    "${uiState.gnaviLogFileName} • Key $maskedAuth"
                                hasAuthKey -> "Key $maskedAuth • ${uiState.connectionState}"
                                else -> "Chạm logo Mi Fitness 6 lần → lưu wearablelog → chọn file .zip mới nhất."
                            },
                            color = ChaosColor.copy(alpha = 0.72f),
                            fontSize = 10.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                uiState.gnaviLogImportStatus?.let { status ->
                    Text(
                        text = status,
                        color = if (status.startsWith("Đã nhập")) CyanEnergy else GoldTien,
                        fontSize = 10.sp,
                        lineHeight = 13.sp
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showGnaviWizard = true },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("gnavi_open_wizard_button"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        border = BorderStroke(1.dp, CyanEnergy.copy(alpha = 0.7f))
                    ) {
                        Icon(Icons.Default.HelpOutline, contentDescription = null, tint = CyanEnergy, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.gnavi_wizard_open_btn),
                            color = CyanEnergy,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = openLogPicker,
                        enabled = !uiState.isImportingGnaviLog,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("gnavi_pick_log_button"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GoldTien)
                    ) {
                        Icon(Icons.Default.Description, contentDescription = null, tint = BgDark, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.gnavi_wizard_pick_log),
                            color = BgDark,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (hasAuthKey && bandSelected) {
                    OutlinedButton(
                        onClick = { viewModel.connectGnaviBleDirect() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("gnavi_direct_ble_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        border = BorderStroke(1.dp, GreenLife.copy(alpha = 0.65f))
                    ) {
                        Text(
                            text = stringResource(R.string.gnavi_wizard_connect_ble),
                            color = GreenLife,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    val statusColor = when {
                        uiState.connectionState.startsWith("Đã kết nối") ||
                            uiState.connectionState.startsWith("Đang kết nối trên máy") ||
                            uiState.connectionState.startsWith("Đã liên kết") ||
                            uiState.connectionState.startsWith("Đã ghép đôi") -> GreenLife
                        uiState.connectionState.startsWith("Lỗi") ||
                            uiState.connectionState.startsWith("Thiếu") -> RedBlood
                        else -> GoldTien
                    }
                    Text(
                        text = "Trạng thái: ${uiState.connectionState}",
                        color = statusColor,
                        fontSize = 10.sp,
                        lineHeight = 14.sp
                    )
                    val showMiFitnessForceStop = miFitnessInstalled && (
                        uiState.connectionState.contains("Mi Fitness đang giữ") ||
                            uiState.connectionState.contains("Hết thời gian chờ BLE") ||
                            uiState.connectionState.contains("mã 133")
                        )
                    if (showMiFitnessForceStop) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.parse("package:$MI_FITNESS_PACKAGE")
                                        )
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("gnavi_force_stop_mifit_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            border = BorderStroke(1.dp, GoldTien.copy(alpha = 0.65f))
                        ) {
                            Text(
                                text = "Mở Cài đặt Mi Fitness (Buộc dừng nếu muốn BLE trực tiếp)",
                                color = GoldTien,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(BgDark.copy(alpha = 0.9f), CyanEnergy.copy(alpha = 0.08f))
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Dẫn đường Truy Tung sang Mi Band",
                        color = ChaosColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (bandSelected) "Đích: ${uiState.gnaviBandName}" else "Chưa gắn thiết bị Bluetooth",
                        color = if (bandSelected) CyanEnergy else GoldTien,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = uiState.gnaviBridgeEnabled,
                    onCheckedChange = { viewModel.setGnaviBridgeEnabled(it) },
                    modifier = Modifier.testTag("gnavi_bridge_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = BgDark,
                        checkedTrackColor = CyanEnergy
                    )
                )
            }

            Spacer(Modifier.height(10.dp))
            GnaviChecklistRow(
                icon = Icons.Default.Bluetooth,
                title = if (bandSelected) "1. Đã ghép: ${uiState.gnaviBandName}" else "1. Mi Band đã ghép đôi Bluetooth",
                subtitle = when {
                    !uiState.hasBluetoothConnectPerm -> "Cần cấp quyền Thiết bị lân cận để đọc Mi Band đã kết nối."
                    !uiState.isBluetoothEnabled -> "Hãy bật Bluetooth trên điện thoại."
                    bandSelected -> "MAC ${uiState.gnaviBandAddress} • Tự đồng bộ qua Mi Fitness."
                    else -> "Bấm Quét vòng đã ghép đôi hoặc mở Mi Fitness để liên kết."
                },
                ready = bandSelected && uiState.isBluetoothEnabled,
                actionLabel = if (!uiState.hasBluetoothConnectPerm) "Cấp quyền" else stringResource(R.string.gnavi_btn_find_bonded),
                testTag = "gnavi_step_bluetooth",
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !uiState.hasBluetoothConnectPerm) {
                        runCatching { btConnectLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) }
                    } else if (!uiState.isBluetoothEnabled) {
                        runCatching { context.startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
                    } else {
                        viewModel.refreshBondedWearables()
                        if (uiState.bondedWearables.isEmpty()) {
                            Toast.makeText(context, "Chưa thấy thiết bị ghép đôi. Hãy ghép trong Mi Fitness/Bluetooth.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            )

            if (uiState.bondedWearables.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    uiState.bondedWearables.take(4).forEach { device ->
                        val isSelected = device.address == uiState.gnaviBandAddress
                        OutlinedButton(
                            onClick = { viewModel.selectGnaviBand(device.name, device.address) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("gnavi_bonded_${device.address}"),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSelected) GreenLife else GoldTien.copy(alpha = 0.35f)
                            )
                        ) {
                            Text(
                                text = (if (isSelected) "✓ " else "") + "${device.name} (${device.address})",
                                color = if (isSelected) GreenLife else ChaosColor,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            GnaviChecklistRow(
                icon = Icons.Default.NotificationsActive,
                title = "2. Quyền Thông báo sang vòng",
                subtitle = "Vào Mi Fitness → Thiết bị → Thông báo ứng dụng → bật HowAPP.",
                ready = notifGranted,
                actionLabel = if (notifGranted) "Cài đặt TB" else "Cấp quyền",
                testTag = "gnavi_step_notifications",
                onAction = {
                    if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        runCatching { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                    } else {
                        openAppNotificationSettings(context)
                    }
                }
            )

            Spacer(Modifier.height(8.dp))
            GnaviChecklistRow(
                icon = Icons.Default.BatteryChargingFull,
                title = "3. Chạy nền (Tắt tối ưu pin)",
                subtitle = "Giữ GPS và dẫn đường sang Mi Band không bị ngắt khi tắt màn hình.",
                ready = batteryUnrestricted,
                actionLabel = if (batteryUnrestricted) "Đã bật" else "Tắt giới hạn",
                testTag = "gnavi_step_battery",
                onAction = { openBatteryOptimizationPrompt(context) }
            )

            Spacer(Modifier.height(8.dp))
            GnaviChecklistRow(
                icon = Icons.Default.LocationOn,
                title = "4. Định vị GPS chính xác",
                subtitle = "Dùng để tính mũi tên chỉ hướng và mốc rung 100m → 40m → 15m.",
                ready = fineLocationGranted,
                actionLabel = if (fineLocationGranted) "Sẵn sàng" else "Cấp GPS",
                testTag = "gnavi_step_location",
                onAction = {
                    if (!fineLocationGranted) {
                        runCatching { locationLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION) }
                    } else {
                        openAppDetailsSettings(context)
                    }
                }
            )

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            runCatching { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                        } else {
                            BandNotificationManager.sendGnaviTestNavigation(context, uiState.gnaviBandName)
                            Toast.makeText(context, "Đã đẩy chỉ đường mẫu lên Mi Band 9.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("gnavi_test_nav_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = CyanEnergy)
                ) {
                    Text(
                        text = stringResource(R.string.gnavi_btn_test_nav),
                        color = BgDark,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = {
                        if (miFitnessInstalled) {
                            runCatching {
                                context.packageManager.getLaunchIntentForPackage(MI_FITNESS_PACKAGE)
                                    ?.let { context.startActivity(it) }
                            }
                        } else {
                            runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("gnavi_open_companion_button"),
                    border = BorderStroke(1.dp, GoldTien.copy(alpha = 0.55f))
                ) {
                    Icon(Icons.Default.OpenInNew, contentDescription = null, tint = GoldTien, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (miFitnessInstalled) stringResource(R.string.gnavi_btn_open_mi_fitness)
                        else stringResource(R.string.gnavi_btn_open_bluetooth),
                        color = GoldTien,
                        fontSize = 10.sp
                    )
                }
            }
        }
    }

    if (showGnaviWizard) {
        GnaviGuideDialog(
            initialStep = 1,
            miFitnessInstalled = miFitnessInstalled,
            onDismiss = { showGnaviWizard = false },
            onOpenMiFitness = {
                if (miFitnessInstalled) {
                    runCatching {
                        context.packageManager.getLaunchIntentForPackage(MI_FITNESS_PACKAGE)
                            ?.let { context.startActivity(it) }
                    }
                } else {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$MI_FITNESS_PACKAGE"))
                        )
                    }
                }
            },
            onPickLogFile = openLogPicker
        )
    }
}

@Composable
private fun GnaviChecklistRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    ready: Boolean,
    actionLabel: String,
    testTag: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(BgDark.copy(alpha = 0.65f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (ready) Icons.Default.CheckCircle else icon,
                contentDescription = null,
                tint = if (ready) GreenLife else RedBlood.copy(alpha = 0.85f),
                modifier = Modifier.size(18.dp).padding(top = 2.dp)
            )
            Column {
                Text(
                    text = title,
                    color = if (ready) ChaosColor else GoldTien,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    color = ChaosColor.copy(alpha = 0.65f),
                    fontSize = 10.sp,
                    lineHeight = 13.sp
                )
            }
        }
        OutlinedButton(
            onClick = onAction,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag(testTag),
            border = BorderStroke(
                1.dp,
                if (ready) GreenLife.copy(alpha = 0.45f) else CyanEnergy.copy(alpha = 0.7f)
            )
        ) {
            Text(
                text = actionLabel,
                color = if (ready) GreenLife else CyanEnergy,
                fontSize = 10.sp,
                maxLines = 1
            )
        }
    }
}

private fun openAppNotificationSettings(context: Context) {
    runCatching {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        }
        context.startActivity(intent)
    }
}

private fun openBatteryOptimizationPrompt(context: Context) {
    val requested = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm != null && !pm.isIgnoringBatteryOptimizations(context.packageName)) {
                context.startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                )
                true
            } else {
                false
            }
        } else {
            false
        }
    }.getOrDefault(false)

    if (!requested) {
        runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
    }
}

private fun openAppDetailsSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        )
    }
}
