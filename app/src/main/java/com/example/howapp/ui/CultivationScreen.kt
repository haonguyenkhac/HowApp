package com.example.howapp.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.howapp.viewmodel.CultivationViewModel
import com.example.howapp.viewmodel.MapViewModel
import com.example.howapp.ui.theme.*
import com.example.howapp.data.QiType
import android.net.Uri
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalContext

@Composable
fun CultivationScreen(viewModel: CultivationViewModel, mapViewModel: MapViewModel, healthConnectStatus: Int) {
    val uiState by viewModel.uiState.collectAsState()
    val mapUiState by mapViewModel.uiState.collectAsState()
    val level = uiState.level

    // Chỉ số cộng gộp từ hai nguồn: linh thú đang ngự và trang bị đang mang.
    val effectiveStats = remember(
        uiState.level,
        uiState.statSTR, uiState.statDEX, uiState.statCON, uiState.statINT,
        uiState.statWIS, uiState.statWIL, uiState.statCHA, uiState.statLUK,
        uiState.statPER, uiState.statRES,
        mapUiState.equippedStatBonuses,
        mapUiState.equipment
    ) {
        val gearBonuses = mapUiState.equippedStatBonusesFromGear
        fun bonusFor(stat: com.example.howapp.data.map.StatType): Float =
            (mapUiState.equippedStatBonuses[stat] ?: 0f) + (gearBonuses[stat] ?: 0f)
        com.example.howapp.viewmodel.PlayerBattleStats(
            level = uiState.level,
            str = uiState.statSTR + bonusFor(com.example.howapp.data.map.StatType.STR),
            dex = uiState.statDEX + bonusFor(com.example.howapp.data.map.StatType.DEX),
            con = uiState.statCON + bonusFor(com.example.howapp.data.map.StatType.CON),
            int = uiState.statINT + bonusFor(com.example.howapp.data.map.StatType.INT),
            wis = uiState.statWIS + bonusFor(com.example.howapp.data.map.StatType.WIS),
            wil = uiState.statWIL + bonusFor(com.example.howapp.data.map.StatType.WIL),
            cha = uiState.statCHA + bonusFor(com.example.howapp.data.map.StatType.CHA),
            luk = uiState.statLUK + bonusFor(com.example.howapp.data.map.StatType.LUK),
            per = uiState.statPER + bonusFor(com.example.howapp.data.map.StatType.PER),
            res = uiState.statRES + bonusFor(com.example.howapp.data.map.StatType.RES)
        )
    }

    // Trận đấu thắng cộng EXP qua adminAddExp (API sẵn có) — chỉ chạy đúng 1 lần khi outcome chuyển sang VICTORY.
    LaunchedEffect(mapUiState.battleState?.outcome) {
        val battle = mapUiState.battleState
        if (battle?.outcome == com.example.howapp.viewmodel.BattleOutcome.VICTORY) {
            viewModel.adminAddExp(battle.rewardExp)
            mapViewModel.grantBattleRewardCurrency()
        }
    }

    // Hệ số linh địa nằm ở MapViewModel nhưng EXP do CultivationViewModel giữ — nối tại đây.
    LaunchedEffect(Unit) {
        viewModel.setLinhDiaBonusProvider { mapViewModel.currentLinhDiaCultivationBonus() }
        viewModel.setStandingLinhDiaNameProvider {
            val poi = mapViewModel.uiState.value.standingInLinhDia
            poi?.realName?.takeIf { it.isNotBlank() } ?: poi?.type?.displayName ?: ""
        }
        viewModel.setNavCueProvider { mapViewModel.uiState.value.activeNavUpdate }
        viewModel.setPillConsumers(
            expBoost = { mapViewModel.consumeExpBoostIfActive() },
            tribulationShield = { mapViewModel.consumeTribulationShieldIfActive() }
        )
    }

    LaunchedEffect(mapUiState.activeNavUpdate, uiState.isBleEncrypted) {
        viewModel.pushNavigationOverBleIfReady(mapUiState.activeNavUpdate)
    }

    val notifContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(uiState.showBreakthrough, uiState.level) {
        if (uiState.showBreakthrough) {
            com.example.howapp.data.BandNotificationManager.notifyBreakthroughReady(
                context = notifContext.applicationContext,
                realmName = com.example.howapp.utils.RealmSystem.getFullRealmName(uiState.level),
                level = uiState.level
            )
        }
    }

    // Slot ngự thú mở thêm theo Đại Cảnh Giới.
    LaunchedEffect(uiState.level) { mapViewModel.updatePetSlots(uiState.level) }

    // Tự động tương tác khi đi tới sát thực thể phải khởi được trận đấu mà không cần người
    // chơi chạm vào marker, nên MapViewModel cần sẵn chỉ số thay vì chờ UI truyền vào.
    LaunchedEffect(effectiveStats) { mapViewModel.updatePlayerStats(effectiveStats) }

    // Ngũ hành bản thân, thiên thời và buff quyết định sát thương, nhưng chỉ CultivationViewModel biết.
    LaunchedEffect(uiState.dominantQi, uiState.currentWeather?.type, uiState.activeBuffs) {
        mapViewModel.updateCombatContext(
            playerElement = uiState.dominantQi,
            weatherQi = uiState.currentWeather?.type?.qi,
            buffs = uiState.activeBuffs
        )
    }

    // --- Nhật Khoá: hai ViewModel giữ hai nửa dữ liệu nên nối tại đây, cùng kiểu với thưởng trận đấu ---

    // Bước chân hôm nay (Health Connect) đẩy sang tiến độ nhiệm vụ.
    LaunchedEffect(uiState.steps) { mapViewModel.reportDailySteps(uiState.steps) }

    // Báo cáo luyện hoá hiện ra đúng khi một lần luyện công thành công.
    LaunchedEffect(uiState.showCultivationReport) {
        if (uiState.showCultivationReport) mapViewModel.reportCultivationSession()
    }

    // EXP thưởng nhiệm vụ do MapViewModel ghi nhận, CultivationViewModel mới là nơi giữ tu vi.
    LaunchedEffect(mapUiState.questExpToGrant) {
        if (mapUiState.questExpToGrant > 0f) {
            viewModel.adminAddExp(mapUiState.questExpToGrant)
            mapViewModel.consumeQuestExp()
        }
    }

    var showEquipmentShop by remember { mutableStateOf(false) }
    var showFurnace by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        // LỚP 1: MÀN HÌNH CHÍNH
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                // Đổi tab có chuyển cảnh mờ + dịch nhẹ, thay vì thay thế đột ngột.
                // Bản đồ (tab 5) bị loại khỏi animation cả khi vào lẫn khi rời: MapView không nên
                // chồng hình khi fadeOut hoặc bị giữ sống sau khi đổi tab.
                AnimatedContent(
                    targetState = uiState.selectedTab,
                    transitionSpec = {
                        if (targetState == 5 || initialState == 5) {
                            fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
                        } else {
                            (fadeIn(tween(Motion.STANDARD)) +
                                slideInVertically(tween(Motion.STANDARD)) { it / 14 })
                                .togetherWith(fadeOut(tween(Motion.QUICK)))
                        }
                    },
                    label = "tabSwitch"
                ) { tab ->
                when (tab) {
                    0 -> TabTuLuyen(
                        uiState = uiState,
                        viewModel = viewModel,
                        claimableQuestCount = com.example.howapp.data.map.DailyQuest.claimableCount(mapUiState.dailyQuest),
                        onQuestClick = { viewModel.setShowQuests(true) }
                    )
                    1 -> TabCanhGioi(uiState, viewModel)
                    2 -> TabTuiDo(
                        caughtPets = mapUiState.caughtPets,
                        currency = mapUiState.currency,
                        onToggleEquip = mapViewModel::togglePetEquipped,
                        petSlots = mapUiState.petSlots,
                        onSummonInAr = { mapViewModel.startArSummon(it) },
                        equipment = mapUiState.equipment,
                        pillStockOf = { mapUiState.pillCount(it) },
                        pillEffects = mapUiState.pillEffects,
                        onToggleGear = { mapViewModel.toggleEquipmentEquipped(it) },
                        onUpgradeGear = { mapViewModel.upgradeEquipment(it) },
                        onOpenShop = { showEquipmentShop = true },
                        onOpenFurnace = { showFurnace = true },
                        onConsumePill = { mapViewModel.consumePill(it) }
                    )
                    3 -> TabCaiDat(uiState, viewModel, healthConnectStatus)
                    4 -> Box(Modifier.fillMaxSize()) { /* Placeholder để hiển thị lớp 5 */ }
                    5 -> LocationPermissionGate(mapViewModel) { MapScreen(mapViewModel, effectiveStats) }
                }
                }
            }
            BottomNavBar(
                selectedTab = uiState.selectedTab,
                onTabSelected = { 
                    if (it == 4) {
                        viewModel.setShowAttributesPopup(true)
                    } else {
                        viewModel.setSelectedTab(it)
                        viewModel.setShowAttributesPopup(false)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }

        // LỚP 2: DIALOG/POPUP (Cấp thấp)
        if (uiState.showCultivationReport) {
            CultivationReportDialog(
                report = uiState.lastCultivationReport,
                onDismiss = { viewModel.dismissCultivationReport() }
            )
        }

        if (showEquipmentShop) {
            EquipmentShopDialog(
                linhThach = mapUiState.currency?.linhThach ?: 0,
                playerLevel = uiState.level,
                onBuy = { mapViewModel.buyEquipment(it, uiState.level) },
                onDismiss = { showEquipmentShop = false }
            )
        }

        if (showFurnace) {
            FurnaceDialog(
                linhThach = mapUiState.currency?.linhThach ?: 0,
                yeuDan = mapUiState.currency?.yeuDan ?: 0,
                playerLevel = uiState.level,
                onCraft = { mapViewModel.craftPill(it, uiState.level) },
                onDismiss = { showFurnace = false }
            )
        }

        mapUiState.inventoryNotice?.let { notice ->
            AlertDialog(
                onDismissRequest = { mapViewModel.dismissInventoryNotice() },
                confirmButton = {
                    TextButton(onClick = { mapViewModel.dismissInventoryNotice() }) {
                        Text("XÁC NHẬN", color = GoldTien)
                    }
                },
                text = { Text(notice) }
            )
        }

        mapUiState.equipError?.let { equipErr ->
            AlertDialog(
                onDismissRequest = { mapViewModel.dismissEquipError() },
                confirmButton = { TextButton(onClick = { mapViewModel.dismissEquipError() }) { Text("ĐÃ HIỂU") } },
                title = { Text("Ngự Thú Có Hạn") },
                text = { Text(equipErr) }
            )
        }

        if (uiState.showQuests) {
            DailyQuestDialog(
                progress = mapUiState.dailyQuest,
                onClaim = { mapViewModel.claimQuestReward(it) },
                onDismiss = { viewModel.setShowQuests(false) }
            )
        }

        uiState.syncMessage?.let { syncMsg ->
            AlertDialog(
                onDismissRequest = { viewModel.dismissSyncMessage() },
                confirmButton = { TextButton(onClick = { viewModel.dismissSyncMessage() }) { Text("XÁC NHẬN") } },
                title = { Text("Thông báo") },
                text = { Text(syncMsg) }
            )
        }

        if (uiState.showDiagnostics) {
            AlertDialog(
                onDismissRequest = { viewModel.setShowDiagnostics(false) },
                confirmButton = { TextButton(onClick = { viewModel.setShowDiagnostics(false) }) { Text("ĐÓNG") } },
                title = { Text("Kính Chiếu Yêu (Raw Data)") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        val data = uiState.rawHealthData
                        if (data == null) {
                            CircularProgressIndicator()
                        } else {
                            Text("Steps: ${data.steps}", fontSize = 12.sp)
                            Text("HR: ${data.heartRate} (Max: ${data.heartRateMax}, Min: ${data.heartRateMin})", fontSize = 12.sp)
                            Text("Calories: ${data.calories}", fontSize = 12.sp)
                            Text("SPO2: ${data.spo2}", fontSize = 12.sp)
                            Text("Sleep: ${data.sleepDurationMinutes}m", fontSize = 12.sp)
                            Text("Active: ${data.activeMinutes}m", fontSize = 12.sp)
                            Text("Stress: ${data.stressLevel}", fontSize = 12.sp)
                        }
                    }
                }
            )
        }

        // LỚP 3: THIÊN KIẾP (Ưu tiên cao hơn màn hình chính)
        if (uiState.showTribulation) {
            BackHandler { viewModel.dismissTribulation() }
            TribulationScreen(
                uiState = uiState,
                onResolve = { viewModel.resolveTribulation() },
                onDismiss = { viewModel.dismissTribulation() }
            )
        }

        // LỚP 4: CHI TIẾT SỨC KHỎE
        AnimatedVisibility(
            visible = uiState.showHeartRateDetail,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            BackHandler { viewModel.setShowHeartRateDetail(false) }
            HeartRateDetailScreen(uiState, { viewModel.setShowHeartRateDetail(false) }, { viewModel.updateSelectedPeriod(it) })
        }
        AnimatedVisibility(
            visible = uiState.showSleepDetail,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            BackHandler { viewModel.setShowSleepDetail(false) }
            SleepDetailScreen(
                uiState = uiState, 
                onBack = { viewModel.setShowSleepDetail(false) },
                onPeriodSelected = { viewModel.updateSelectedPeriod(it) }
            )
        }
        AnimatedVisibility(
            visible = uiState.showTodayDetail,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            BackHandler { viewModel.setShowTodayDetail(false) }
            TodayDataDetailScreen(uiState, { viewModel.setShowTodayDetail(false) }, { viewModel.updateSelectedPeriod(it) })
        }
        AnimatedVisibility(
            visible = uiState.showSPO2Detail,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            BackHandler { viewModel.setShowSPO2Detail(false) }
            SPO2DetailScreen(uiState, { viewModel.setShowSPO2Detail(false) }, { viewModel.updateSelectedPeriod(it) })
        }
        AnimatedVisibility(
            visible = uiState.showStressDetail,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            BackHandler { viewModel.setShowStressDetail(false) }
            StressDetailScreen(uiState, { viewModel.setShowStressDetail(false) }, { viewModel.updateSelectedPeriod(it) })
        }
        AnimatedVisibility(
            visible = uiState.showRealmDetail,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            BackHandler { viewModel.setShowRealmDetail(false) }
            RealmDetailScreen(level, { viewModel.setShowRealmDetail(false) })
        }
        AnimatedVisibility(
            visible = uiState.showHistoryLog,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            BackHandler { viewModel.setShowHistoryLog(false) }
            HistoryLogScreen { viewModel.setShowHistoryLog(false) }
        }

        // LỚP 5: THÔNG SỐ BẢN THỂ
        AnimatedVisibility(
            visible = uiState.showAttributesPopup,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            BackHandler { 
                viewModel.setShowAttributesPopup(false)
                if (uiState.selectedTab == 4) viewModel.setSelectedTab(0)
            }
            AttributeDetailScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = { 
                    viewModel.setShowAttributesPopup(false)
                    if (uiState.selectedTab == 4) viewModel.setSelectedTab(0)
                }
            )
        }

        // LỚP 6: LINH KHÍ CHI LỘ
        AnimatedVisibility(
            visible = uiState.showQiDetail,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            BackHandler { viewModel.setShowQiDetail(false) }
            QiHistoryScreen(
                uiState = uiState,
                onBack = { viewModel.setShowQiDetail(false) },
                onPeriodSelected = { viewModel.updateSelectedPeriod(it) }
            )
        }

        // LỚP 7: CẢNH GIỚI AR — nằm trên tất cả, kể cả thanh điều hướng, vì camera cần toàn màn hình
        mapUiState.arSession?.let { session ->
            BackHandler { mapViewModel.dismissArSession() }
            ArEncounterScreen(
                session = session,
                onOutcome = { mapViewModel.resolveArOutcome(it) },
                onDismiss = { mapViewModel.dismissArSession() }
            )
        }
    }
}

@Composable
fun CultivationReportDialog(report: Map<QiType, Float>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("KẾT ĐAN", color = GoldTien) } },
        containerColor = SurfaceDark,
        title = { Text("BÁO CÁO LUYỆN HÓA", color = GoldTien, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                report.forEach { (type, amount) ->
                    val (label, color) = when(type) {
                        QiType.FIRE -> "Hỏa Khí" to FireQiColor
                        QiType.WATER -> "Thủy Khí" to WaterQiColor
                        QiType.WOOD -> "Mộc Khí" to WoodQiColor
                        QiType.METAL -> "Kim Khí" to MetalQiColor
                        else -> "Thổ Khí" to EarthQiColor
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(label, color = Color.Gray)
                        Text("+${String.format(java.util.Locale.getDefault(), "%.2f", amount)}", color = color, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    )
}

@Composable
fun CategoryTab(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(40.dp)
            .background(if (selected) GoldTien.copy(0.1f) else Color.Transparent, MaterialTheme.shapes.medium)
            .background(if (selected) Color.Transparent else Color.White.copy(0.05f), MaterialTheme.shapes.medium)
            .clickable { onClick() }
            .padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) GoldTien else Color.Gray,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            softWrap = false,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@Composable
fun SettingItemClickable(icon: ImageVector, title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(36.dp).background(Color.White.copy(0.05f), MaterialTheme.shapes.small), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = GoldTien, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, color = Color.White, fontSize = 14.sp)
            Text(value, color = Color.Gray, fontSize = 12.sp)
        }
        Spacer(Modifier.weight(1f))
        Icon(Icons.Default.ChevronRight, null, tint = Color.Gray)
    }
}

@Composable
fun SettingItem(icon: ImageVector, title: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).background(Color.White.copy(0.05f), MaterialTheme.shapes.small), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = GoldTien, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, color = Color.White, fontSize = 14.sp)
            Text(value, color = Color.Gray, fontSize = 12.sp)
        }
    }
}

@Composable
fun HealthConnectStatusSection(status: Int) {
    val context = LocalContext.current
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(0.03f)),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(0.05f))
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if(status == 1) Icons.Default.CheckCircle else Icons.Default.Error,
                    contentDescription = null,
                    tint = if(status == 1) Color.Green else Color.Yellow,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = if(status == 1) "Đã kết nối Health Connect" else "Chưa cài đặt Health Connect",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            if (status != 1) {
                Spacer(Modifier.height(8.dp))
                Text("Vui lòng cài đặt ứng dụng Health Connect từ Play Store để đồng bộ dữ liệu tu luyện.", color = Color.Gray, fontSize = 11.sp)
                Button(
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            data = Uri.parse("healthconnect://onboarding")
                        }
                        try {
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            val marketIntent = Intent(Intent.ACTION_VIEW).apply {
                                data = Uri.parse("market://details?id=com.google.android.apps.healthdata")
                            }
                            runCatching { context.startActivity(marketIntent) }
                        }
                    },
                    modifier = Modifier.padding(top = 8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.DarkGray)
                ) {
                    Text("CÀI ĐẶT NGAY", fontSize = 10.sp)
                }
            }
        }
    }
}
