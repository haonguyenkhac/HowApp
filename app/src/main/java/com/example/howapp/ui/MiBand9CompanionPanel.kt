package com.example.howapp.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.howapp.R
import com.example.howapp.data.BandNotificationManager
import com.example.howapp.data.CultivationPath
import com.example.howapp.data.WatchSyncProtocol
import com.example.howapp.ui.theme.BgDark
import com.example.howapp.ui.theme.ChaosColor
import com.example.howapp.ui.theme.CyanEnergy
import com.example.howapp.ui.theme.DemonicColor
import com.example.howapp.ui.theme.GoldTien
import com.example.howapp.ui.theme.GreenLife
import com.example.howapp.ui.theme.OrthodoxColor
import com.example.howapp.ui.theme.RedBlood
import com.example.howapp.ui.theme.SurfaceDark
import com.example.howapp.utils.CultivationUtils
import com.example.howapp.utils.RealmSystem
import com.example.howapp.viewmodel.CultivationUiState
import com.example.howapp.viewmodel.CultivationViewModel
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun MiBand9CompanionSection(
    uiState: CultivationUiState,
    viewModel: CultivationViewModel
) {
    val context = LocalContext.current
    var showImportDialog by remember { mutableStateOf(false) }
    var showBridgeDialog by remember { mutableStateOf(false) }
    var pendingActionAfterPerm by remember { mutableStateOf<String?>(null) }
    val realmName = remember(uiState.level) { RealmSystem.getFullRealmName(uiState.level) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            when (pendingActionAfterPerm) {
                "enable" -> viewModel.setWatchAlertsEnabled(true)
                "test" -> {
                    viewModel.setWatchAlertsEnabled(true)
                    BandNotificationManager.sendTestAlert(context, realmName, uiState.steps)
                    Toast.makeText(context, "Đã gửi thông báo thử lên hệ thống.", Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            Toast.makeText(context, "Chưa có quyền gửi thông báo sang Mi Band 9.", Toast.LENGTH_SHORT).show()
        }
        pendingActionAfterPerm = null
    }

    val exportRpkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.assets.open("howapp_miband9.rpk").use { input ->
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        input.copyTo(output)
                    } ?: error("Không mở được nơi lưu file")
                }
            }.onSuccess {
                Toast.makeText(
                    context,
                    "Đã lưu howapp_miband9_v1.2.0.rpk! Mở bằng Notify for Xiaomi để cài vào vòng.",
                    Toast.LENGTH_LONG
                ).show()
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    "Lỗi xuất .rpk: ${err.message ?: "không rõ"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    val lastSyncLabel = remember(uiState.watchLastSyncMs) {
        if (uiState.watchLastSyncMs <= 0L) {
            null
        } else {
            SimpleDateFormat("HH:mm dd/MM", Locale.getDefault()).format(Date(uiState.watchLastSyncMs))
        }
    }

    Spacer(Modifier.height(16.dp))
    HorizontalDivider(color = GoldTien.copy(alpha = 0.25f))
    Spacer(Modifier.height(14.dp))

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp),
        color = SurfaceDark,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, GoldTien.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Watch,
                    contentDescription = null,
                    tint = GoldTien,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.miband_section_title),
                    color = GoldTien,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.miband_section_subtitle),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                fontSize = 11.sp,
                lineHeight = 15.sp
            )

            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                MiBand9WatchFacePreview(uiState = uiState, realmName = realmName)
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(BgDark.copy(alpha = 0.7f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = stringResource(R.string.miband_alerts_toggle_title),
                        color = ChaosColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.miband_alerts_toggle_desc),
                        color = ChaosColor.copy(alpha = 0.65f),
                        fontSize = 10.sp,
                        lineHeight = 13.sp
                    )
                }
                Switch(
                    checked = uiState.watchAlertsEnabled,
                    onCheckedChange = { checked ->
                        if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !BandNotificationManager.hasNotificationPermission(context)
                        ) {
                            pendingActionAfterPerm = "enable"
                            runCatching { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                        } else {
                            viewModel.setWatchAlertsEnabled(checked)
                        }
                    },
                    modifier = Modifier.testTag("miband_alerts_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = BgDark,
                        checkedTrackColor = GoldTien
                    )
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        viewModel.buildAndPushWatchSnapshot(context)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("miband_push_sync_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = GoldTien)
                ) {
                    Icon(Icons.Default.Sync, contentDescription = null, tint = BgDark, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.miband_btn_push_sync),
                        color = BgDark,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = { showImportDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("miband_import_sync_button"),
                    border = BorderStroke(1.dp, CyanEnergy.copy(alpha = 0.7f))
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, tint = CyanEnergy, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.miband_btn_import_sync),
                        color = CyanEnergy,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !BandNotificationManager.hasNotificationPermission(context)
                        ) {
                            pendingActionAfterPerm = "test"
                            runCatching { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                        } else {
                            BandNotificationManager.sendTestAlert(context, realmName, uiState.steps)
                            Toast.makeText(context, "Đã gửi thông báo thử lên hệ thống.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("miband_test_alert_button"),
                    border = BorderStroke(1.dp, GoldTien.copy(alpha = 0.45f))
                ) {
                    Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = GoldTien, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.miband_btn_test_alert),
                        color = GoldTien,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = { showBridgeDialog = true },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("miband_bridge_info_button"),
                    border = BorderStroke(1.dp, ChaosColor.copy(alpha = 0.35f))
                ) {
                    Icon(Icons.Default.Key, contentDescription = stringResource(R.string.miband_btn_bridge_info), tint = ChaosColor, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.miband_btn_bridge_info),
                        color = ChaosColor,
                        fontSize = 10.sp
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            exportRpkLauncher.launch("howapp_miband9_v1.2.0.rpk")
                        }.onFailure {
                            Toast.makeText(context, "Không mở được trình lưu file.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("miband_export_rpk_button"),
                    border = BorderStroke(1.dp, CyanEnergy.copy(alpha = 0.7f))
                ) {
                    Icon(Icons.Default.FileDownload, contentDescription = null, tint = CyanEnergy, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.miband_btn_export_rpk),
                        color = CyanEnergy,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = { viewModel.sendExperimentalRpkViaBle(context) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("miband_send_rpk_ble_button"),
                    border = BorderStroke(1.dp, GoldTien.copy(alpha = 0.65f))
                ) {
                    Text(
                        text = stringResource(R.string.miband_btn_rpk_ble_test),
                        color = GoldTien,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            uiState.rpkBleTransferStatus?.let { rpkStatus ->
                val rpkColor = when {
                    rpkStatus.startsWith("Đã xếp hàng") -> GreenLife
                    rpkStatus.startsWith("Không đọc") || rpkStatus.startsWith("Lỗi") -> RedBlood
                    else -> GoldTien.copy(alpha = 0.9f)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = rpkStatus,
                    color = rpkColor,
                    fontSize = 10.sp,
                    lineHeight = 13.sp
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = "Đồng bộ gần nhất: ${lastSyncLabel ?: stringResource(R.string.miband_never_synced)}",
                color = ChaosColor.copy(alpha = 0.65f),
                fontSize = 10.sp
            )

            uiState.watchSyncStatus?.let { status ->
                val statusColor = when {
                    status.startsWith("Đây là gói") ||
                        status.startsWith("Sai loại") ||
                        status.startsWith("Lỗi") ||
                        status.startsWith("JSON") ||
                        status.startsWith("Dữ liệu") ||
                        status.startsWith("Gói tin") -> RedBlood
                    status.startsWith("Chưa") || status.startsWith("Không") -> GoldTien
                    else -> GreenLife
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = status,
                    color = statusColor,
                    fontSize = 10.sp,
                    lineHeight = 14.sp
                )
            }

            if (uiState.watchLastExportJson.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = {
                        copyTextToClipboard(context, "HowAPP SYNC_STATE", uiState.watchLastExportJson)
                        Toast.makeText(context, "Đã sao chép gói JSON SYNC_STATE.", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.testTag("miband_copy_payload_button")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, tint = CyanEnergy, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.miband_btn_copy_payload),
                        color = CyanEnergy,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }

    if (showImportDialog) {
        var inputJson by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text(stringResource(R.string.miband_import_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.miband_import_dialog_hint),
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = inputJson,
                        onValueChange = { inputJson = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 110.dp)
                            .testTag("miband_import_json_input"),
                        placeholder = {
                            Text(
                                "{\"type\":\"WATCH_REPORT\",\"deltaSteps\":600,\"meditationMinutes\":10,\"avgHr\":74,\"spo2\":98}",
                                fontSize = 11.sp
                            )
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (viewModel.applyWatchReportJson(inputJson)) {
                            showImportDialog = false
                        }
                    },
                    modifier = Modifier.testTag("miband_import_confirm_button")
                ) {
                    Text(stringResource(R.string.miband_import_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text("ĐÓNG")
                }
            }
        )
    }

    if (showBridgeDialog) {
        AlertDialog(
            onDismissRequest = { showBridgeDialog = false },
            title = { Text(stringResource(R.string.miband_bridge_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Dùng khi nối mini-app miband9-vela qua Notify for Xiaomi / Tasker / Interconnect:",
                        fontSize = 12.sp
                    )
                    Text(
                        text = "• App → Vòng:\n${WatchSyncProtocol.ACTION_WATCH_PUSH_STATE}",
                        fontSize = 10.sp
                    )
                    Text(
                        text = "• Vòng → App:\n${WatchSyncProtocol.ACTION_WATCH_REPORT}",
                        fontSize = 10.sp
                    )
                    Text(
                        text = "• Extra keys: \"${WatchSyncProtocol.EXTRA_PAYLOAD}\" và \"${WatchSyncProtocol.EXTRA_BRIDGE_TOKEN}\"",
                        fontSize = 10.sp
                    )
                    Text(
                        text = "Mã cầu nối hiện tại: ${uiState.watchBridgeToken}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                copyTextToClipboard(context, "HowAPP Bridge Token", uiState.watchBridgeToken)
                                Toast.makeText(context, "Đã sao chép mã cầu nối.", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Chép mã")
                        }
                        TextButton(onClick = { viewModel.regenerateWatchBridgeToken() }) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.miband_btn_regenerate_token))
                        }
                    }
                    Text(
                        text = "Bản .rpk v1.2.0 (đã ký) được tích hợp sẵn trong app — bấm \"Lưu .rpk\" để lấy về điện thoại hoặc \"Thử nạp BLE\" để gửi thử mảnh Protobuf qua BLE.",
                        fontSize = 10.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showBridgeDialog = false }) {
                    Text("ĐÃ HIỂU")
                }
            }
        )
    }
}

@Composable
private fun MiBand9WatchFacePreview(
    uiState: CultivationUiState,
    realmName: String
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val calendar = remember(nowMs) {
        Calendar.getInstance().apply { timeInMillis = nowMs }
    }
    val hourText = remember(nowMs) { "%02d".format(calendar.get(Calendar.HOUR_OF_DAY)) }
    val minuteText = remember(nowMs) { "%02d".format(calendar.get(Calendar.MINUTE)) }
    val dateText = remember(nowMs) {
        SimpleDateFormat("dd/MM", Locale.getDefault()).format(Date(nowMs))
    }
    val isYang = remember(nowMs) { CultivationUtils.isYang(calendar.get(Calendar.HOUR_OF_DAY)) }

    val accent = when (uiState.currentPath) {
        CultivationPath.ORTHODOX -> OrthodoxColor
        CultivationPath.DEMONIC -> DemonicColor
        CultivationPath.CHAOS -> CyanEnergy
    }
    val secondary = when (uiState.currentPath) {
        CultivationPath.ORTHODOX -> CyanEnergy
        CultivationPath.DEMONIC -> RedBlood
        CultivationPath.CHAOS -> GoldTien
    }

    val progress = (uiState.totalExp / uiState.expGoal.coerceAtLeast(1f)).coerceIn(0f, 1f)
    val realmParts = remember(realmName) { realmName.split("•").map { it.trim() } }
    val majorRealm = realmParts.firstOrNull().orEmpty()
    val minorRealm = realmParts.getOrNull(1).orEmpty()

    val infinite = rememberInfiniteTransition(label = "miband9_aura")
    val orbitAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing)),
        label = "orbit"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val previewCd = stringResource(R.string.miband_preview_cd)
    Box(
        modifier = Modifier
            .width(124.dp)
            .aspectRatio(192f / 490f)
            .clip(RoundedCornerShape(percent = 46))
            .background(BgDark)
            .border(
                width = 3.dp,
                brush = Brush.verticalGradient(listOf(accent.copy(alpha = 0.8f), secondary.copy(alpha = 0.4f), accent.copy(alpha = 0.8f))),
                shape = RoundedCornerShape(percent = 46)
            )
            .semantics { contentDescription = previewCd }
            .testTag("miband_watchface_preview")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.5f, size.height * 0.47f)
            val radius = size.width * 0.36f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.24f * pulse), Color.Transparent),
                    center = center,
                    radius = radius * 1.6f
                ),
                radius = radius * 1.6f,
                center = center
            )
            drawCircle(
                color = accent.copy(alpha = 0.18f),
                radius = radius,
                center = center,
                style = Stroke(width = 4.dp.toPx())
            )
            drawArc(
                color = accent,
                startAngle = -90f,
                sweepAngle = 360f * progress,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            )
            val rad = orbitAngle * (PI.toFloat() / 180f)
            val orbPos = Offset(
                center.x + cos(rad) * radius,
                center.y + sin(rad) * radius
            )
            drawCircle(color = secondary, radius = 3.dp.toPx(), center = orbPos)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (isYang) "DƯƠNG • $dateText" else "ÂM • $dateText",
                    color = accent.copy(alpha = 0.9f),
                    fontSize = 7.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "$hourText:$minuteText",
                    color = ChaosColor,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = 26.sp
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "C.${uiState.level}",
                    color = secondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = majorRealm,
                    color = ChaosColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "${(progress * 100).toInt()}%",
                    color = accent,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${uiState.steps} bước",
                        color = ChaosColor,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "HR ${if (uiState.heartRate > 0) uiState.heartRate else "--"} • O₂ ${if (uiState.spo2 > 0) "${uiState.spo2}%" else "--"}",
                        color = ChaosColor.copy(alpha = 0.75f),
                        fontSize = 7.sp
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.16f))
                            .border(1.dp, accent.copy(alpha = 0.7f), CircleShape)
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("TỌA", color = accent, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(SurfaceDark)
                            .border(1.dp, secondary.copy(alpha = 0.65f), CircleShape)
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("ĐB", color = secondary, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun copyTextToClipboard(context: Context, label: String, text: String) {
    runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}
