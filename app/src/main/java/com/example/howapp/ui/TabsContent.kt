package com.example.howapp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.howapp.data.CultivationPath
import com.example.howapp.ui.theme.*
import com.example.howapp.utils.RealmSystem
import com.example.howapp.viewmodel.CultivationUiState
import com.example.howapp.viewmodel.CultivationViewModel
import androidx.health.connect.client.PermissionController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.asComposeRenderEffect
import android.graphics.RuntimeShader
import org.intellij.lang.annotations.Language
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.ShaderBrush

@Language("AGSL")
const val QI_SHADER_SRC = """
    uniform float2 iResolution;
    uniform float iTime;
    uniform float4 iColor;
    uniform float iIntensity;

    float hash(float n) { return fract(sin(n) * 43758.5453123); }
    
    float noise(float3 x) {
        float3 p = floor(x);
        float3 f = fract(x);
        f = f * f * (3.0 - 2.0 * f);
        float n = p.x + p.y * 57.0 + 113.0 * p.z;
        return lerp(lerp(lerp(hash(n + 0.0), hash(n + 1.0), f.x),
                        lerp(hash(n + 57.0), hash(n + 58.0), f.x), f.y),
                    lerp(lerp(hash(n + 113.0), hash(n + 114.0), f.x),
                        lerp(hash(n + 170.0), hash(n + 171.0), f.x), f.y), f.z);
    }

    half4 main(float2 fragCoord) {
        float2 uv = (fragCoord - 0.5 * iResolution.xy) / min(iResolution.y, iResolution.x);
        float d = length(uv);
        
        float v = 0.0;
        for(float i = 1.0; i < 4.0; i++) {
            v += noise(float3(uv * i * 3.0, iTime * 0.5)) / i;
        }
        
        float mask = smoothstep(0.4, 0.1, d);
        float glow = exp(-d * 4.0) * iIntensity;
        
        float3 color = iColor.rgb * (v + glow);
        return half4(color * mask, mask * (v + glow));
    }
"""

@Composable
fun LinhCanShaderVisualization(
    color: Color,
    intensity: Float,
    modifier: Modifier = Modifier
) {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
        // Fallback cho Android cũ
        Box(modifier.background(color.copy(alpha = 0.2f), CircleShape))
        return
    }

    val shader = remember { runCatching { RuntimeShader(QI_SHADER_SRC) }.getOrNull() }
    val brush = remember(shader) { shader?.let { ShaderBrush(it) } }
    if (shader == null || brush == null) {
        Box(modifier.background(color.copy(alpha = 0.2f), CircleShape))
        return
    }

    val infiniteTransition = rememberInfiniteTransition(label = "ShaderTime")
    val time by infiniteTransition.animateFloat(
        initialValue = 0f, targetValue = 100f,
        animationSpec = infiniteRepeatable(tween(50000, easing = LinearEasing)),
        label = "time"
    )

    Canvas(modifier) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        runCatching {
            shader.setFloatUniform("iResolution", size.width, size.height)
            shader.setFloatUniform("iTime", time)
            shader.setFloatUniform("iColor", color.red, color.green, color.blue, color.alpha)
            shader.setFloatUniform("iIntensity", intensity)

            drawRect(
                brush = brush,
                size = size
            )
        }
    }
}

@Composable
fun TabTuLuyen(
    uiState: CultivationUiState,
    viewModel: CultivationViewModel,
    claimableQuestCount: Int = 0,
    onQuestClick: () -> Unit = {}
) {
    val level = uiState.level
    
    val themeColor = remember(uiState.currentPath) {
        when(uiState.currentPath) {
            CultivationPath.ORTHODOX -> OrthodoxColor
            CultivationPath.DEMONIC -> DemonicColor
            CultivationPath.CHAOS -> ChaosColor
        }
    }

    val backgroundBrush = remember(uiState.currentPath) {
        when(uiState.currentPath) {
            CultivationPath.DEMONIC -> Brush.verticalGradient(listOf(Color(0xFF1A0505), Color(0xFF0F0505)))
            CultivationPath.CHAOS -> Brush.verticalGradient(listOf(ChaosSecondary, Color(0xFF0F172A), BgDark))
            else -> Brush.verticalGradient(listOf(BgDark, BgDark))
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
    ) {
        item {
            HeaderUserSection(
                name = uiState.userName,
                level = level,
                avatarUri = uiState.avatarUri,
                onHistoryClick = { viewModel.setShowHistoryLog(true) },
                onSyncSettingsClick = { viewModel.setShowSyncSettings(true) }
            )
        }
        
        item { Box(Modifier.enterFromBottom(0)) { HeavenlyEyeSection(uiState.currentWeather) } }

        item {
            // 420dp: hình cần khoảng 320 cho tỉ lệ dễ coi, cộng ~100 cho khối chữ bên dưới.
            // Trước đây chỉ cấp 320 trong khi bên trong khai báo cứng 390 nên chữ đè lên hình.
            Box(modifier = Modifier.fillMaxWidth().height(420.dp)) {
                LinhCanVisualization(
                    isSyncing = uiState.isSyncing,
                    exp = uiState.totalExp.toInt(),
                    level = level,
                    expGoal = uiState.expGoal.toInt(),
                    heartRate = uiState.heartRate,
                    path = uiState.currentPath,
                    onSyncClick = { viewModel.triggerSync() }
                )
                
                // Hai cột icon căn giữa theo cả khung 420dp, nhưng vùng hình chỉ chiếm phần trên
                // (~310dp) vì khối chữ đã lấy phần dưới. Không nhấc lên thì nhãn cuối cột tụt
                // xuống sát tên cảnh giới — đúng chỗ "Thuộc Tính" bị chen vào chữ.
                val sideColumnLift = (-48).dp

                Column(
                    Modifier.padding(start = 16.dp).align(Alignment.CenterStart)
                        .offset(y = sideColumnLift).width(60.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    QuestMenuIcon(claimableQuestCount, onClick = onQuestClick)
                    MenuIcon(Icons.Default.Inventory2, "Túi Đồ", onClick = { viewModel.setSelectedTab(2) })
                }

                Column(
                    Modifier.padding(end = 16.dp).align(Alignment.CenterEnd)
                        .offset(y = sideColumnLift).width(60.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    IconButton(
                        onClick = { viewModel.setSelectedTab(1) }, 
                        modifier = Modifier.size(50.dp).clip(CircleShape).background(GoldTien.copy(0.1f)).border(BorderStroke(1.dp, GoldTien.copy(0.3f)), CircleShape)
                    ) {
                        Icon(Icons.Default.EmojiEvents, "Độ Kiếp", tint = GoldTien)
                    }
                    Text("Độ Kiếp", color = Color.Gray, fontSize = 8.sp)

                    IconButton(
                        onClick = { viewModel.setShowAttributesPopup(true) }, 
                        modifier = Modifier.size(50.dp).clip(CircleShape).background(themeColor.copy(0.1f)).border(BorderStroke(1.dp, themeColor.copy(0.3f)), CircleShape)
                    ) {
                        Icon(Icons.Default.QueryStats, "Thuộc Tính", tint = themeColor)
                    }
                    Text("Thuộc Tính", color = Color.Gray, fontSize = 8.sp)
                }
            }
        }

        item {
            Box(Modifier.enterFromBottom(1)) { VitalitySection(uiState) }
        }

        item {
            if (uiState.stressLevel > 70) {
                val context = androidx.compose.ui.platform.LocalContext.current
                LaunchedEffect(Unit) {
                    com.example.howapp.utils.HapticUtils.vibrate(context)
                }
                Card(
                    Modifier.padding(16.dp).fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = RedBlood.copy(0.1f)),
                    border = BorderStroke(1.dp, RedBlood)
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, null, tint = RedBlood)
                        Spacer(Modifier.width(12.dp))
                        Text("TÂM MA QUẤY NHIỄU! Stress quá cao, hãy tĩnh tâm thiền định.", color = RedBlood, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Row(
                Modifier.enterFromBottom(2).padding(16.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                TodayStepsCard(
                    uiState.steps, 
                    uiState.calories.toInt(), 
                    uiState.distance / 1000.0, 
                    uiState.activeMinutes,
                    onClick = { viewModel.setShowTodayDetail(true) },
                    Modifier.weight(1.2f)
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    SleepMiniCard(uiState.sleepMinutes, onClick = { viewModel.setShowSleepDetail(true) }, Modifier.fillMaxWidth())
                    StressMiniCard(uiState.stressLevel, onClick = { viewModel.setShowStressDetail(true) }, Modifier.fillMaxWidth())
                }
            }
        }

        item {
            Row(
                Modifier.enterFromBottom(3).padding(horizontal = 16.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                HeartRateCard(uiState.heartRate, onClick = { viewModel.setShowHeartRateDetail(true) }, Modifier.weight(1f))
                SPO2MiniCard(uiState.spo2, onClick = { viewModel.setShowSPO2Detail(true) }, Modifier.weight(1f))
            }
        }

        item { Box(Modifier.enterFromBottom(4)) { BuffSection(uiState) } }
        item {
            Box(Modifier.enterFromBottom(5)) {
                TuLuyenButtonArea(
                    onSyncClick = { viewModel.triggerSync() },
                    onTamMaClick = { viewModel.setShowStressDetail(true) },
                    isSyncing = uiState.isSyncing
                )
            }
        }
        item { Spacer(Modifier.height(100.dp)) }
    }
}

@Composable
fun TabCanhGioi(uiState: CultivationUiState, viewModel: CultivationViewModel) {
    val level = uiState.level
    val progress = if (uiState.expGoal <= 0f || !uiState.totalExp.isFinite() || !uiState.expGoal.isFinite()) {
        0f
    } else {
        (uiState.totalExp / uiState.expGoal).coerceIn(0f, 1f)
    }
    
    val themeColor = remember(uiState.currentPath) {
        when(uiState.currentPath) {
            CultivationPath.ORTHODOX -> OrthodoxColor
            CultivationPath.DEMONIC -> DemonicColor
            CultivationPath.CHAOS -> ChaosColor
        }
    }

    Scaffold(
        containerColor = BgDark,
        floatingActionButton = {
            if (progress >= 1.0f) {
                ExtendedFloatingActionButton(
                    onClick = { viewModel.startTribulation() },
                    icon = { Icon(Icons.Default.FlashOn, null) },
                    text = { Text("ĐỘ KIẾP", fontWeight = FontWeight.Black) },
                    containerColor = themeColor,
                    contentColor = Color.Black
                )
            }
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(16.dp))
            Text("CON ĐƯỜNG TRƯỜNG SINH", color = GoldTien, fontSize = 20.sp, fontWeight = FontWeight.Black)
            Text("Đạo hữu đang theo: ${uiState.currentPath.name}", color = Color.Gray, fontSize = 12.sp)
            
            Spacer(Modifier.height(24.dp))
            
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 100.dp)) {
                items(20) { i ->
                    val displayLevel = level + i
                    val isCurrent = i == 0
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(if (isCurrent) GoldTien.copy(alpha = 0.1f) else SurfaceDark, RoundedCornerShape(12.dp))
                            .border(1.dp, if (isCurrent) GoldTien else Color.Transparent, RoundedCornerShape(12.dp))
                            .padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(if (isCurrent) GoldTien else Color.Gray.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                            Text("$displayLevel", color = if (isCurrent) Color.Black else Color.Gray, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(RealmSystem.getFullRealmName(displayLevel), color = if (isCurrent) GoldTien else Color.White, fontSize = 16.sp, fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal)
                            if (isCurrent) {
                                Text("Hiện tại (${(progress * 100).toInt()}%)", color = GoldTien, fontSize = 10.sp)
                                LinearProgressIndicator(
                                    progress = { progress },
                                    color = GoldTien,
                                    trackColor = Color.White.copy(0.05f),
                                    modifier = Modifier.padding(top = 4.dp).fillMaxWidth().height(2.dp).clip(CircleShape)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TabTuiDo(
    caughtPets: List<com.example.howapp.data.map.LinhThuEntity> = emptyList(),
    currency: com.example.howapp.data.map.PlayerCurrencyEntity? = null,
    onToggleEquip: (Long, Boolean) -> Unit = { _, _ -> },
    petSlots: Int = 1,
    onSummonInAr: (String) -> Unit = {},
    equipment: List<com.example.howapp.data.map.EquipmentEntity> = emptyList(),
    pillStockOf: (com.example.howapp.data.map.PillDef) -> Int = { 0 },
    pillEffects: com.example.howapp.data.map.PillEffectEntity = com.example.howapp.data.map.PillEffectEntity(),
    onToggleGear: (Long) -> Unit = {},
    onUpgradeGear: (Long) -> Unit = {},
    onOpenShop: () -> Unit = {},
    onOpenFurnace: () -> Unit = {},
    onConsumePill: (com.example.howapp.data.map.PillDef) -> Unit = {}
) {
    val equippedCount = caughtPets.count { it.equipped }
    var section by remember { mutableStateOf(0) }

    Column(modifier = Modifier.fillMaxSize().background(BgDark)) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            CurrencyBadge("💎", currency?.linhThach ?: 0, "Linh Thạch")
            CurrencyBadge("🔮", currency?.yeuDan ?: 0, "Yêu Đan")
            CurrencyBadge("📜", currency?.buaThuPhuc ?: 0, "Bùa Thu Phục")
        }

        // Ba khoang của túi đồ. Tách ra vì mỗi khoang có cách tương tác khác nhau hẳn —
        // nhồi cả ba vào một danh sách thì không ai tìm được gì.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Linh Thú", "Trang Bị", "Đan Dược").forEachIndexed { index, label ->
                val selected = section == index
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) GoldTien.copy(0.18f) else Color.White.copy(0.04f))
                        .border(
                            1.dp,
                            if (selected) GoldTien.copy(0.6f) else Color.White.copy(0.08f),
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { section = index }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        color = if (selected) GoldTien else Color.Gray,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        when (section) {
            1 -> {
                EquipmentSection(
                    owned = equipment,
                    linhThach = currency?.linhThach ?: 0,
                    onToggleEquip = onToggleGear,
                    onUpgrade = onUpgradeGear,
                    onOpenShop = onOpenShop
                )
                return@Column
            }
            2 -> {
                PillSection(
                    stockOf = pillStockOf,
                    effects = pillEffects,
                    onOpenFurnace = onOpenFurnace,
                    onConsume = onConsumePill
                )
                return@Column
            }
        }

        if (caughtPets.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Inventory2, null, modifier = Modifier.size(64.dp), tint = Color.Gray.copy(alpha = 0.3f))
                    Text("Túi đồ trống không", color = Color.Gray)
                    Text("Hãy dò tìm trên Bản Đồ để thu phục linh thú", color = Color.Gray, fontSize = 12.sp)
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("LINH THÚ CÁC", color = GoldTien, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text(
                    "Ngự Thú: $equippedCount/$petSlots",
                    color = if (equippedCount >= petSlots) RedBlood else Color.Gray,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                "Linh thú đã trang bị vừa cộng chỉ số, vừa đánh kèm trong chiến đấu.",
                color = Color.Gray,
                fontSize = 9.sp,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            androidx.compose.foundation.lazy.LazyColumn(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(caughtPets, key = { it.uid }) { pet ->
                    val def = com.example.howapp.data.map.MonsterCatalog.byId(pet.monsterDefId)
                    Row(
                        Modifier.fillMaxWidth()
                            .background(
                                if (pet.equipped) GoldTien.copy(0.08f) else Color.White.copy(0.05f),
                                MaterialTheme.shapes.medium
                            )
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        com.example.howapp.ui.sprite.MonsterVisual(
                            defId = pet.monsterDefId,
                            emojiFallback = def?.emoji ?: "🐾",
                            sizeDp = 34
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(pet.nickname ?: def?.displayName ?: "Linh thú vô danh", color = Color.White, fontWeight = FontWeight.Bold)
                            Text(
                                "${def?.rarity ?: ""} · ${def?.element ?: ""}" +
                                    (def?.statBonusType?.let { " · +${def.statBonusAmount.toInt()} $it" } ?: ""),
                                color = Color.Gray,
                                fontSize = 11.sp
                            )
                        }
                        IconButton(onClick = { onSummonInAr(pet.monsterDefId) }) {
                            Icon(
                                Icons.Default.Visibility,
                                "Triệu hồi trong AR",
                                tint = CyanEnergy,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        androidx.compose.material3.Switch(
                            checked = pet.equipped,
                            onCheckedChange = { onToggleEquip(pet.uid, it) },
                            colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = GoldTien)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CurrencyBadge(emoji: String, amount: Int, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$emoji $amount", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Color.Gray, fontSize = 9.sp)
    }
}

@Composable
fun TabCaiDat(uiState: CultivationUiState, viewModel: CultivationViewModel, healthConnectStatus: Int) {
    var activeCategory by remember { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize().background(BgDark).padding(16.dp)) {
        Text("TÀNG KINH CÁC (CÀI ĐẶT)", color = GoldTien, fontSize = 20.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(16.dp))
        
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CategoryTab("Chung", activeCategory == 0, Modifier.weight(1f)) { activeCategory = 0 }
            CategoryTab("Đồng bộ", activeCategory == 1, Modifier.weight(1f)) { activeCategory = 1 }
            CategoryTab("Thử nghiệm", activeCategory == 3, Modifier.weight(1f)) { activeCategory = 3 }
            CategoryTab("Nâng cao", activeCategory == 2, Modifier.weight(1f)) { activeCategory = 2 }
        }

        Spacer(Modifier.height(24.dp))

        val scrollModifier = if (activeCategory != 3) {
            Modifier.weight(1f).verticalScroll(rememberScrollState())
        } else {
            Modifier.weight(1f)
        }
        Column(
            modifier = scrollModifier,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            when (activeCategory) {
                0 -> {
                    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri ->
                        uri?.let { viewModel.updateAvatar(it.toString()) }
                    }
                    var showNameDialog by remember { mutableStateOf(false) }
                    var showLinkDialog by remember { mutableStateOf(false) }

                    SettingItemClickable(Icons.Default.Person, "Tên Đạo Hữu", uiState.userName) { showNameDialog = true }
                    SettingItemClickable(Icons.Default.Image, "Avatar từ máy", "Đổi ảnh đại diện") {
                        runCatching { launcher.launch("image/*") }
                    }
                    SettingItemClickable(Icons.Default.Link, "Avatar từ link", "Dán URL ảnh/GIF") { showLinkDialog = true }
                    SettingItem(Icons.Default.History, "Nhật ký tu luyện", "Xem lịch sử")

                    if (showNameDialog) {
                        var newName by remember { mutableStateOf(uiState.userName) }
                        AlertDialog(
                            onDismissRequest = { showNameDialog = false },
                            confirmButton = { TextButton(onClick = { viewModel.updateUserName(newName); showNameDialog = false }) { Text("LƯU") } },
                            title = { Text("Đổi Danh Xưng") },
                            text = { OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("Tên mới") }) }
                        )
                    }
                    if (showLinkDialog) {
                        var link by remember { mutableStateOf("") }
                        AlertDialog(
                            onDismissRequest = { link = ""; showLinkDialog = false },
                            confirmButton = { TextButton(onClick = { viewModel.updateAvatar(link); showLinkDialog = false }) { Text("XÁC NHẬN") } },
                            title = { Text("Nhập Link Ảnh/GIF") },
                            text = { OutlinedTextField(value = link, onValueChange = { link = it }, label = { Text("Dán link vào đây") }) }
                        )
                    }
                }
                1 -> {
                    val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                        PermissionController.createRequestPermissionResultContract()
                    ) { viewModel.checkHealthPermissions() }

                    Text("Phương thức đồng bộ:", color = Color.Gray, fontSize = 12.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = { viewModel.updateSyncMode(0) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = if (uiState.syncMode == 0) CyanEnergy else Color.DarkGray)
                        ) { Text("Health Connect", fontSize = 10.sp, color = if (uiState.syncMode == 0) Color.Black else Color.White, maxLines = 1) }
                        Button(
                            onClick = { viewModel.updateSyncMode(2) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = if (uiState.syncMode == 2) GreenLife else Color.DarkGray)
                        ) { Text("Gnavi (Band 9)", fontSize = 10.sp, color = if (uiState.syncMode == 2) Color.Black else Color.White, maxLines = 1) }
                        Button(
                            onClick = { viewModel.updateSyncMode(1) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = if (uiState.syncMode == 1) GoldTien else Color.DarkGray)
                        ) { Text("BLE Auth Key", fontSize = 10.sp, color = if (uiState.syncMode == 1) Color.Black else Color.White, maxLines = 1) }
                    }
                    when (uiState.syncMode) {
                        0 -> {
                            HealthConnectStatusSection(healthConnectStatus)
                            if (!uiState.hasHealthPermissions) {
                                Spacer(Modifier.height(8.dp))
                                Button(
                                    onClick = { runCatching { permissionLauncher.launch(viewModel.healthManager.healthPermissions) } },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = RedBlood.copy(0.2f)),
                                    border = BorderStroke(1.dp, RedBlood)
                                ) {
                                    Text("CẤP QUYỀN TRUY CẬP DỮ LIỆU", color = RedBlood, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        2 -> {
                            GnaviConnectionPanel(uiState = uiState, viewModel = viewModel)
                        }
                        else -> {
                            Text("Thiết bị: ${uiState.selectedBleDeviceAddress.ifEmpty { "Chưa chọn" }}", color = GoldTien, fontSize = 11.sp)
                            Text("Trạng thái: ${uiState.connectionState}", color = Color.Gray, fontSize = 10.sp)
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(
                                value = uiState.bleAuthKey,
                                onValueChange = { viewModel.updateBleAuthKey(it.trim()) },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(androidx.compose.ui.res.stringResource(com.example.howapp.R.string.miband_ble_auth_label), fontSize = 10.sp) },
                                singleLine = true
                            )
                            Spacer(Modifier.height(6.dp))
                            Button(
                                onClick = { viewModel.startBleScan() },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color.DarkGray)
                            ) {
                                Text(if (uiState.isScanning) "Đang quét BLE..." else "Quét thiết bị", color = GoldTien)
                            }
                            if (uiState.discoveredDevices.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                uiState.discoveredDevices.take(6).forEach { device ->
                                    val label = remember(device) {
                                        runCatching { "${device.name ?: "Thiết bị BLE"} (${device.address})" }
                                            .getOrDefault(device.address)
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.connectToBleDevice(device) },
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 2.dp),
                                        border = BorderStroke(1.dp, GoldTien.copy(alpha = 0.35f))
                                    ) {
                                        Text(label, color = ChaosColor, fontSize = 10.sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                    if (uiState.syncMode != 2) {
                        Spacer(Modifier.height(10.dp))
                        GnaviConnectionPanel(uiState = uiState, viewModel = viewModel)
                    }
                    MiBand9CompanionSection(uiState = uiState, viewModel = viewModel)
                }
                2 -> {
                    Text("HỖ TRỢ TU LUYỆN", color = GoldTien, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { viewModel.setShowDiagnostics(true) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)), border = BorderStroke(1.dp, GoldTien.copy(alpha = 0.3f))) {
                        Icon(Icons.Default.BugReport, null, tint = GoldTien, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Kính Chiếu Yêu (RAW Data)", color = GoldTien, fontSize = 11.sp)
                    }

                    Spacer(Modifier.height(24.dp))
                    Text("CẤM THUẬT (NGUY HIỂM)", color = RedBlood, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    
                    var showRebirthDialog by remember { mutableStateOf(false) }
                    Button(
                        onClick = { showRebirthDialog = true }, 
                        modifier = Modifier.fillMaxWidth(), 
                        colors = ButtonDefaults.buttonColors(containerColor = RedBlood.copy(0.05f)),
                        border = BorderStroke(1.dp, RedBlood.copy(0.3f))
                    ) {
                        Icon(Icons.Default.AutoFixHigh, null, tint = RedBlood, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("LUÂN HỒI CHUYỂN KIẾP", color = RedBlood, fontSize = 11.sp)
                    }
                    Text("Xóa bỏ tu vi hiện tại và tính toán lại từ đầu.", color = Color.Gray, fontSize = 9.sp)

                    if (showRebirthDialog) {
                        AlertDialog(
                            onDismissRequest = { showRebirthDialog = false },
                            title = { Text("Xác nhận Luân Hồi?") },
                            text = { Text("Toàn bộ tu vi hiện tại sẽ bị xóa bỏ. Hệ thống sẽ quét dữ liệu sức khỏe trong 30 ngày qua để tái thiết lập cảnh giới và thuộc tính chuẩn xác cho bạn. Tiếp tục?") },
                            confirmButton = {
                                TextButton(onClick = { 
                                    viewModel.performRebirth()
                                    showRebirthDialog = false 
                                }) { Text("XÁC NHẬN", color = RedBlood) }
                            },
                            dismissButton = {
                                TextButton(onClick = { showRebirthDialog = false }) { Text("HỦY") }
                            }
                        )
                    }

                    Spacer(Modifier.height(16.dp))
                    Text("Phiên bản: 1.2.0-RPG", color = Color.Gray, fontSize = 11.sp)

                    Spacer(Modifier.height(24.dp))
                    MiuiPowerSavingHint()
                }
                3 -> {
                    AdminTestPanel(viewModel)
                }
            }
            if (activeCategory != 3) {
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AdminTestPanel(viewModel: CultivationViewModel) {
    val uiState by viewModel.uiState.collectAsState()
    var selectedStat by remember { mutableStateOf("STR") }
    var statValue by remember { mutableStateOf("10") }

    Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("KHU VỰC THỬ NGHIỆM (ADMIN)", color = GoldTien, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        
        // 1. CHỌN CON ĐƯỜNG (PATH)
        Text("Con Đường Tu Hành", color = Color.White, fontSize = 12.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                CultivationPath.ORTHODOX to "Tiên Đạo",
                CultivationPath.DEMONIC to "Ma Đạo",
                CultivationPath.CHAOS to "Song Tu"
            ).forEach { (path, label) ->
                Button(
                    onClick = { viewModel.adminSetPath(path) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (uiState.currentPath == path) GoldTien else Color.DarkGray
                    ),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text(label, fontSize = 10.sp, color = if (uiState.currentPath == path) Color.Black else Color.White)
                }
            }
        }

        // 2. TOGGLE BUFFS
        Text("Trạng Thái Buff", color = Color.White, fontSize = 12.sp)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            com.example.howapp.data.BuffType.entries.forEach { buff ->
                val isActive = uiState.activeBuffs.contains(buff)
                FilterChip(
                    selected = isActive,
                    onClick = { viewModel.adminToggleBuff(buff) },
                    label = { Text(buff.label, fontSize = 10.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = GoldTien.copy(0.2f),
                        selectedLabelColor = GoldTien
                    )
                )
            }
        }

        // 3. CHỈNH SỬA THUỘC TÍNH
        Card(colors = CardDefaults.cardColors(containerColor = Color.White.copy(0.05f))) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Chỉnh sửa Thuộc Tính", color = Color.White, fontSize = 12.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = selectedStat,
                        onValueChange = { selectedStat = it },
                        label = { Text("Mã (STR, DEX,...)") },
                        modifier = Modifier.weight(1f),
                        textStyle = TextStyle(color = Color.White, fontSize = 12.sp)
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(
                        value = statValue,
                        onValueChange = { statValue = it },
                        label = { Text("Giá trị") },
                        modifier = Modifier.weight(1f),
                        textStyle = TextStyle(color = Color.White, fontSize = 12.sp)
                    )
                }
                Button(
                    onClick = { viewModel.adminSetStat(selectedStat.uppercase(), statValue.toFloatOrNull() ?: 10f) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = GoldTien.copy(0.2f))
                ) {
                    Text("ÁP DỤNG", color = GoldTien)
                }
            }
        }

        // 4. CÁC NÚT NHANH
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { viewModel.adminAddExp(500f) }, modifier = Modifier.weight(1f)) {
                Text("+500 EXP", fontSize = 10.sp)
            }
            Button(onClick = { viewModel.adminForceTribulation() }, modifier = Modifier.weight(1f)) {
                Text("ĐỘ KIẾP", fontSize = 10.sp)
            }
        }

        Text("Gợi ý: Ma Đạo nhận x3 EXP, Tiên Đạo đột phá 100%.", color = Color.Gray, fontSize = 10.sp)
    }
}

@Composable
fun MiuiPowerSavingHint() {
    val context = LocalContext.current
    val isMiui = remember {
        context.packageManager.hasSystemFeature("com.miui")
    }

    if (isMiui) {
        var showDialog by remember { mutableStateOf(false) }
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = RedBlood.copy(alpha = 0.05f)),
            border = BorderStroke(1.dp, RedBlood.copy(alpha = 0.2f))
        ) {
            Column(Modifier.padding(12.dp)) {
                Text("Xiaomi/MIUI", color = RedBlood, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text("Nếu app đóng ngay sau khi mở, hãy tắt Tối ưu pin và bật Autostart.", color = Color.Gray, fontSize = 10.sp)
                Spacer(Modifier.height(8.dp))
                Button(onClick = { showDialog = true }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = RedBlood.copy(alpha = 0.1f))) {
                    Text("Hướng dẫn MIUI", fontSize = 10.sp, color = RedBlood)
                }
            }
        }

        if (showDialog) {
            AlertDialog(
                onDismissRequest = { showDialog = false },
                title = { Text("Cài đặt MIUI", color = RedBlood) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("1. Mở Cài đặt > Ứng dụng > Quản lý ứng dụng > HowAPP", color = Color.White)
                        Text("2. Bật 'Tự động khởi động' (Autostart)", color = Color.White)
                        Text("3. Bật 'Không tối ưu pin' (Không giới hạn)", color = Color.White)
                        Text("4. Khóa app trong thanh gần đây", color = Color.White)
                    }
                },
                confirmButton = { TextButton(onClick = { showDialog = false }) { Text("ĐÃ HIỂU", color = RedBlood) } }
            )
        }
    }
}
