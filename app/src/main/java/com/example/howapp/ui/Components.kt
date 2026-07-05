package com.example.howapp.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.howapp.data.CultivationPath
import com.example.howapp.data.QiType
import com.example.howapp.gdx.CultivationGdxRenderer
import com.example.howapp.ui.theme.*
import com.example.howapp.utils.RealmSystem
import java.util.Locale

@Composable
fun LinhCanGdxVisualization(
    isSyncing: Boolean,
    level: Int,
    path: CultivationPath,
    modifier: Modifier = Modifier
) {
    val themeColor = when (path) {
        CultivationPath.ORTHODOX -> OrthodoxColor
        CultivationPath.DEMONIC -> DemonicColor
        CultivationPath.CHAOS -> ChaosColor
    }

    val gdxColor = remember(themeColor) {
        com.badlogic.gdx.graphics.Color(themeColor.red, themeColor.green, themeColor.blue, themeColor.alpha)
    }

    val renderer = remember { CultivationGdxRenderer(level, isSyncing, gdxColor) }

    // Update renderer properties when state changes
    LaunchedEffect(isSyncing, level, gdxColor) {
        renderer.isSyncing = isSyncing
        renderer.level = level
        renderer.themeColor = gdxColor
    }

    Box(modifier = modifier) {
        GdxComposeView(
            listener = renderer,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun HeavenlyEyeSection(weather: com.example.howapp.data.WeatherInfo?) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.03f))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val (icon, desc, qiDesc, color) = when {
            weather == null -> Quad(Icons.Default.Cloud, "Cảm ứng thiên địa...", "Linh khí hỗn loạn", Color.Gray)
            weather.isRaining -> Quad(Icons.Default.Umbrella, "Trời đang mưa lạnh", "Thủy khí nồng đậm", WaterQiColor)
            weather.isSunny -> Quad(Icons.Default.WbSunny, "Trời nắng gắt", "Hỏa khí bộc phát", FireQiColor)
            weather.temp < 20 -> Quad(Icons.Default.AcUnit, "Khí lạnh tràn về", "Kim khí sắc bén", MetalQiColor)
            else -> Quad(Icons.Default.Cloud, "Tiết trời ôn hòa", "Thổ khí bao la", EarthQiColor)
        }
        
        Icon(icon, null, tint = color, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(desc, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(qiDesc, color = color, fontSize = 11.sp)
        }
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

@Composable
fun HeaderUserSection(name: String, level: Int, avatarUri: String, onHistoryClick: () -> Unit, onSyncSettingsClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(45.dp)
                .clip(CircleShape)
                .border(1.dp, GoldTien.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (avatarUri.isNotEmpty()) {
                AsyncImage(
                    model = avatarUri,
                    contentDescription = "Avatar",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(Icons.Default.AccountCircle, null, Modifier.fillMaxSize(), tint = Color.Gray.copy(alpha = 0.5f))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(RealmSystem.getFullRealmName(level), color = Color.Gray, fontSize = 11.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconButton(onClick = onHistoryClick, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.History, null, tint = GoldTien)
            }
            IconButton(onClick = onSyncSettingsClick, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.Settings, null, tint = GoldTien)
            }
        }
    }
}

@Composable
fun LinhCanVisualization(
    isSyncing: Boolean, 
    exp: Int, 
    level: Int, 
    expGoal: Int,
    heartRate: Int, 
    path: CultivationPath = CultivationPath.ORTHODOX,
    onSyncClick: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "LinhCanEffects")
    val context = LocalContext.current
    
    val themeColor = when(path) {
        CultivationPath.ORTHODOX -> OrthodoxColor
        CultivationPath.DEMONIC -> DemonicColor
        CultivationPath.CHAOS -> ChaosColor
    }

    // --- KIỂM TRA TRẠNG THÁI NẠP THƯ VIỆN ---
    val isGdxReady = remember { com.example.howapp.gdx.LibGdxInitializer.isLoaded }

    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(animation = tween(15000, easing = LinearEasing), repeatMode = RepeatMode.Restart),
        label = "rotation"
    )

    val auraScale by infiniteTransition.animateFloat(
        initialValue = 1f, targetValue = 1.15f,
        animationSpec = infiniteRepeatable(animation = tween(2000, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse),
        label = "auraScale"
    )
    val auraAlpha by infiniteTransition.animateFloat(
        initialValue = 0.2f, targetValue = 0.5f,
        animationSpec = infiniteRepeatable(animation = tween(2000, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse),
        label = "auraAlpha"
    )

    val progressTarget = (exp.toFloat() / expGoal).coerceIn(0f, 1f)
    
    val animatedProgress by animateFloatAsState(
        targetValue = progressTarget,
        animationSpec = tween(1500, easing = FastOutSlowInEasing),
        label = "animatedProgress"
    )

    Box(Modifier.fillMaxWidth().height(350.dp), contentAlignment = Alignment.Center) {
        // VÙNG AN TOÀN TRUNG TÂM (Clipping zone)
        Box(
            modifier = Modifier
                .size(320.dp)
                .clip(CircleShape),
            contentAlignment = Alignment.Center
        ) {
            // --- LIBGDX VISUALIZATION (CHỈ CHẠY NẾU NẠP THÀNH CÔNG) ---
            if (isGdxReady) {
                LinhCanGdxVisualization(isSyncing, level, path, Modifier.matchParentSize())
            } else {
                // FALLBACK: Dùng Shader hoặc vẽ cũ nếu GDX lỗi
                LinhCanShaderVisualization(themeColor, if(isSyncing) 2f else 1f, Modifier.matchParentSize())
            }

            Starfield(Modifier.fillMaxSize())
            
            // Thiên Quang (Heavenly Beam) cho Tiên Đạo
            if (path == CultivationPath.ORTHODOX) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .width(120.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, themeColor.copy(0.15f), Color.Transparent)
                            )
                        )
                )
            }

            // Energy Vortex Effect (Bùng nổ linh khí) - Chỉ dùng cho Tiên/Ma
            if (path != CultivationPath.CHAOS) {
                EnergyVortexEffect(
                    modifier = Modifier.size(300.dp),
                    color = themeColor,
                    intensity = if (isSyncing) 2.5f else 1.2f,
                    rayCount = if (isSyncing) 24 else 12
                )
            } else {
                // SONG TU: Sử dụng ảnh GIF đặc biệt (Càn Khôn Hỗn Độn)
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data("https://i.pinimg.com/originals/e1/eb/5f/e1eb5fbc674e213aa360897ba03d2284.gif")
                        .crossfade(true)
                        .build(),
                    contentDescription = "Chaos Energy",
                    modifier = Modifier
                        .size(240.dp)
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            }
            
            // Hào quang nền (Aura background)
            val auraBrush = when(path) {
                CultivationPath.CHAOS -> Brush.radialGradient(
                    0.0f to ChaosColor.copy(0.4f),
                    0.5f to ChaosSecondary.copy(0.6f),
                    1.0f to Color.Transparent
                )
                else -> Brush.radialGradient(listOf(themeColor.copy(0.4f), Color.Transparent))
            }

            Box(
                Modifier
                    .size(260.dp)
                    .graphicsLayer {
                        scaleX = auraScale
                        scaleY = auraScale
                        alpha = auraAlpha
                    }
                    .background(auraBrush, CircleShape)
            )

            PulsatingGlow(Modifier.size(280.dp), heartRate = heartRate, color = themeColor)
            
            // Hiệu ứng LibGDX đã khôi phục thành công trên Stack Java 17
        }

        // Vòng xoay Linh Căn
        if (path == CultivationPath.CHAOS) {
            // Song Tu: Vòng xoay Thái Cực (Cơ bản để lồng vào GIF)
            Canvas(modifier = Modifier.size(260.dp).rotate(rotation)) {
                drawArc(
                    color = ChaosColor.copy(0.3f),
                    startAngle = 0f, sweepAngle = 360f, useCenter = false,
                    style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(15f, 15f)))
                )
            }
        } else {
            Canvas(modifier = Modifier.size(240.dp).rotate(rotation)) {
                val strokeWidthPx = 2.dp.toPx()
                drawArc(
                    brush = Brush.sweepGradient(listOf(themeColor.copy(0.1f), themeColor, themeColor.copy(0.1f))),
                    startAngle = 0f, sweepAngle = 360f, useCenter = false,
                    style = Stroke(width = strokeWidthPx, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 20f)))
                )
            }
        }

        Box(contentAlignment = Alignment.Center, modifier = Modifier.clickable { onSyncClick() }) {
            if (isSyncing) {
                CircularProgressIndicator(modifier = Modifier.size(220.dp), color = themeColor, strokeWidth = 2.dp)
            }
            CircularProgressIndicator(
                progress = { animatedProgress }, modifier = Modifier.size(200.dp),
                color = themeColor, strokeWidth = 6.dp, trackColor = Color.White.copy(alpha = 0.05f)
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val percent = remember(animatedProgress) { (animatedProgress * 100).toInt() }
                Text("Tu vi", color = Color.Gray, fontSize = 12.sp)
                Text("$percent%", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                Text("EXP: ${String.format(Locale.getDefault(), "%,d", exp)} / ${String.format(Locale.getDefault(), "%,d", expGoal)}", color = Color.Gray, fontSize = 10.sp)
                Spacer(Modifier.height(4.dp))
                Text("Tiếp theo: ${RealmSystem.getFullRealmName(level + 1)}", color = themeColor.copy(alpha = 0.6f), fontSize = 9.sp)
            }
        }

        Icon(
            imageVector = when(path) {
                CultivationPath.ORTHODOX -> Icons.Default.SelfImprovement
                CultivationPath.DEMONIC -> Icons.Default.Whatshot
                CultivationPath.CHAOS -> Icons.Default.MotionPhotosAuto
            },
            contentDescription = null,
            modifier = Modifier.size(120.dp).align(Alignment.Center).padding(bottom = 40.dp),
            tint = Color.White.copy(alpha = 0.2f)
        )

        Column(modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val combatPower = remember(exp, level) { (exp * 0.5 + level * 1000).toInt() }
            Text("Lực chiến", color = themeColor.copy(alpha = 0.7f), fontSize = 11.sp, fontStyle = FontStyle.Italic)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(String.format(Locale.getDefault(), "%,d", combatPower), color = themeColor, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Default.Search, null, Modifier.size(14.dp), tint = themeColor.copy(0.5f))
            }
        }
    }
}

@Composable
fun StatusBarsSection(health: Int, maxHealth: Int, qi: Int, maxQi: Int, vitality: Int, maxVitality: Int) {
    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatusCard("Căn Cơ (HP)", health, maxHealth, RedBlood, Icons.Default.Favorite, Modifier.weight(1f))
        StatusCard("Linh Lực (MP)", qi, maxQi, CyanEnergy, Icons.Default.AutoAwesome, Modifier.weight(1f))
        StatusCard("Thần Thức (SP)", vitality, maxVitality, GreenLife, Icons.Default.Eco, Modifier.weight(1f))
    }
}

@Composable
fun StatusCard(label: String, value: Int, max: Int, color: Color, icon: ImageVector, modifier: Modifier = Modifier) {
    val progress = remember(value, max) { (value.toFloat() / max).coerceIn(0f, 1f) }
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(1000, easing = FastOutSlowInEasing),
        label = "ProgressAnimation"
    )

    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = SurfaceDark.copy(alpha = 0.5f)), border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))) {
        Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(30.dp).clip(CircleShape).background(color.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(16.dp), tint = color)
            }
            Text(label, color = Color.Gray, fontSize = 9.sp, modifier = Modifier.padding(top = 4.dp))
            Text("${String.format(Locale.getDefault(), "%,d", value)}/$max", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f))) {
                Box(
                    Modifier
                        .fillMaxWidth(animatedProgress)
                        .fillMaxHeight()
                        .background(
                            Brush.horizontalGradient(
                                listOf(color.copy(alpha = 0.7f), color, color.copy(alpha = 0.7f))
                            )
                        )
                )
            }
        }
    }
}

@Composable
fun BuffSection(uiState: com.example.howapp.viewmodel.CultivationUiState) {
    Column(Modifier.padding(16.dp)) {
        Text("Trạng thái hiện tại", fontSize = 13.sp, color = Color.White, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            // ✨ Linh Thần
            val hasLinhThan = uiState.activeBuffs.contains(com.example.howapp.data.BuffType.LINH_THAN)
            BuffItem(
                Icons.Default.AutoFixHigh, 
                "Linh Thần", 
                if (hasLinhThan) "Sung Mãn" else "Uể Oải", 
                if (hasLinhThan) GoldTien else Color.Gray
            )

            // ⚡ Chiến Ý
            val hasChienY = uiState.activeBuffs.contains(com.example.howapp.data.BuffType.CHIEN_Y)
            BuffItem(
                Icons.Default.FlashOn, 
                "Chiến Ý", 
                if (hasChienY) "Sục Sôi" else "Bình Thường", 
                if (hasChienY) PurpleQi else Color.Gray
            )

            // 🌱 Linh Khí
            val hasLinhKhi = uiState.activeBuffs.contains(com.example.howapp.data.BuffType.LINH_KHI_DOI_DAO)
            BuffItem(
                Icons.Default.Eco, 
                "Linh Khí", 
                if (hasLinhKhi) "Dồi Dào" else "Hao Tổn", 
                if (hasLinhKhi) GreenLife else RedBlood.copy(0.7f)
            )

            // 🌊 Tâm Như / Tâm Ma
            val hasTamNhu = uiState.activeBuffs.contains(com.example.howapp.data.BuffType.TAM_NHU)
            val hasTamMa = uiState.activeBuffs.contains(com.example.howapp.data.BuffType.TAM_MA)
            
            val mindLabel = when {
                hasTamMa -> "Tâm Ma"
                hasTamNhu -> "Tâm Như"
                else -> "Bình Thường"
            }
            val mindColor = when {
                hasTamMa -> RedBlood
                hasTamNhu -> CyanEnergy
                else -> Color.Gray
            }

            BuffItem(
                if (hasTamMa) Icons.Default.Warning else Icons.Default.Psychology, 
                "Tâm Cảnh", 
                mindLabel, 
                mindColor
            )

            Icon(Icons.Default.ChevronRight, null, tint = Color.Gray, modifier = Modifier.align(Alignment.CenterVertically))
        }
    }
}

@Composable
fun VitalitySection(uiState: com.example.howapp.viewmodel.CultivationUiState) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        VitalityBar("Căn Cơ (HP)", uiState.currentHp, uiState.maxHp, RedBlood)
        Spacer(Modifier.height(8.dp))
        VitalityBar("Linh Lực (MP)", uiState.currentMp, uiState.maxMp, CyanEnergy)
        Spacer(Modifier.height(8.dp))
        VitalityBar("Thần Thức (SP)", uiState.currentSp.toFloat(), 100f, PurpleQi)
    }
}

@Composable
fun VitalityBar(label: String, current: Float, max: Float, color: Color) {
    val progress = (current / max).coerceIn(0f, 1f)
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color.Gray, fontSize = 10.sp)
            Text("${current.toInt()} / ${max.toInt()}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color.White.copy(0.1f))) {
            Box(Modifier.fillMaxWidth(progress).fillMaxHeight().clip(CircleShape).background(color))
        }
    }
}
@Composable
fun BuffItem(icon: ImageVector, label1: String, label2: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(45.dp).clip(CircleShape).background(color.copy(alpha = 0.1f)).border(1.dp, color.copy(alpha = 0.3f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp), tint = color)
        }
        Text(label1, fontSize = 8.sp, color = Color.White.copy(0.7f), modifier = Modifier.padding(top = 4.dp))
        Text(label2, fontSize = 8.sp, color = color, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun TuLuyenButtonArea(onSyncClick: () -> Unit) {
    val infiniteTransition = rememberInfiniteTransition(label = "ButtonPulse")
    val scale by infiniteTransition.animateFloat(
        initialValue = 1f, targetValue = 1.05f,
        animationSpec = infiniteRepeatable(animation = tween(1200, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse),
        label = "pulse"
    )

    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth(0.8f)
                .height(80.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(RoundedCornerShape(40.dp))
                .background(Brush.verticalGradient(listOf(GoldTien.copy(0.8f), GoldTien.copy(0.4f))))
                .border(2.dp, GoldTien, RoundedCornerShape(40.dp))
                .clickable { onSyncClick() }, 
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Vận Công Luyện Khí", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
                Text("Luyện hóa linh khí thu thập được", color = Color.White.copy(0.7f), fontSize = 10.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(onClick = {}, modifier = Modifier.weight(1f).height(45.dp), colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark), border = BorderStroke(1.dp, PurpleQi.copy(0.3f)), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Default.FlashOn, null, tint = PurpleQi, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("Khiêu Chiến", fontSize = 8.sp, color = Color.Gray)
                    Text("Tâm Ma", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
            Button(onClick = {}, modifier = Modifier.weight(1f).height(45.dp), colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark), border = BorderStroke(1.dp, CyanEnergy.copy(0.3f)), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Default.NightsStay, null, tint = CyanEnergy, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Công Pháp", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun AttributeCard(uiState: com.example.howapp.viewmodel.CultivationUiState, viewModel: com.example.howapp.viewmodel.CultivationViewModel, level: Int, modifier: Modifier = Modifier) {
    val themeColor = when(uiState.currentPath) {
        CultivationPath.ORTHODOX -> OrthodoxColor
        CultivationPath.DEMONIC -> DemonicColor
        CultivationPath.CHAOS -> ChaosColor
    }

    Column(
        modifier
            .padding(16.dp)
    ) {
        // --- 1. Nhóm Sức Mạnh & Chiến Đấu ---
        StatGroupHeader("SỨC MẠNH & CHIẾN ĐẤU", themeColor)
        StatRow("Lực Đạo (STR)", uiState.statSTR, "Sát thương vật lý thô", themeColor)
        StatRow("Cảm Quan (PER)", uiState.statPER, "Tỉ lệ đánh Chí mạng", themeColor)
        StatRow("Thân Pháp (DEX)", uiState.statDEX, "Né tránh & Tốc độ", themeColor)
        
        Spacer(Modifier.height(16.dp))
        
        // --- 2. Nhóm Căn Cơ & Phòng Ngự ---
        StatGroupHeader("CĂN CƠ & PHÒNG NGỰ", themeColor)
        StatRow("Căn Cơ (CON)", uiState.statCON, "Máu tối đa (HP)", themeColor)
        StatRow("Kháng Tính (RES)", uiState.statRES, "Giảm sát thương MT", themeColor)
        StatRow("Đạo Tâm (WIL)", uiState.statWIL, "Kháng các trạng thái tiêu cực", themeColor)

        Spacer(Modifier.height(16.dp))

        // --- 3. Nhóm Trí Tuệ & Vận Mệnh ---
        StatGroupHeader("TRÍ TUỆ & VẬN MỆNH", themeColor)
        StatRow("Thần Thức (INT)", uiState.statINT, "Năng lượng (MP)", themeColor)
        StatRow("Ngộ Tính (WIS)", uiState.statWIS, "Tốc độ nhận EXP", themeColor)
        StatRow("Phúc Duyên (LUK)", uiState.statLUK, "Tỉ lệ rơi đồ hiếm", themeColor)
        StatRow("Khí Chất (CHA)", uiState.statCHA, "Kỳ ngộ & NPC ẩn", themeColor)

        Spacer(Modifier.height(24.dp))
        
        // --- 4. Linh Khí Tích Lũy ---
        Row(
            Modifier.fillMaxWidth().clickable { viewModel.setShowQiDetail(true) }, 
            horizontalArrangement = Arrangement.SpaceBetween, 
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("LINH KHÍ TÍCH LŨY (NGŨ HÀNH)", color = GoldTien, fontSize = 12.sp, fontWeight = FontWeight.Black)
            Icon(Icons.Default.ChevronRight, null, tint = GoldTien, modifier = Modifier.size(16.dp))
        }
        Text("Nhấn để xem biểu đồ lịch sử luyện hóa", color = Color.Gray, fontSize = 9.sp)
        Spacer(Modifier.height(12.dp))
        
        val qiStats = listOf(
            QiType.FIRE to ("Hỏa" to FireQiColor),
            QiType.WATER to ("Thủy" to WaterQiColor),
            QiType.WOOD to ("Mộc" to WoodQiColor),
            QiType.METAL to ("Kim" to MetalQiColor),
            QiType.EARTH to ("Thổ" to EarthQiColor)
        )
        
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            qiStats.forEach { (type, info) ->
                val (label, color) = info
                val amount = uiState.accumulatedQi[type] ?: 0f
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(6.dp).background(color, CircleShape))
                    Spacer(Modifier.height(4.dp))
                    Text(String.format(Locale.getDefault(), "%.1f", amount), fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold)
                    Text(label, fontSize = 8.sp, color = color)
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = Color.White.copy(0.05f))
        Spacer(Modifier.height(8.dp))
        
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Âm Khí", color = Color.Cyan, fontSize = 11.sp)
            Text(String.format(Locale.getDefault(), "%.1f", uiState.yinEnergy), color = Color.White, fontSize = 11.sp)
            Spacer(Modifier.width(16.dp))
            Text("Dương Khí", color = Color.Red, fontSize = 11.sp)
            Text(String.format(Locale.getDefault(), "%.1f", uiState.yangEnergy), color = Color.White, fontSize = 11.sp)
        }
    }
}

@Composable
fun StatGroupHeader(title: String, color: Color) {
    Column {
        Text(title, color = color.copy(alpha = 0.7f), fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
        Spacer(Modifier.height(4.dp))
        HorizontalDivider(Modifier.width(40.dp), thickness = 2.dp, color = color)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun StatRow(label: String, value: Float, desc: String, themeColor: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column {
            Text(label, fontSize = 13.sp, color = Color.White, fontWeight = FontWeight.Bold)
            Text(desc, fontSize = 9.sp, color = Color.Gray)
        }
        Text(String.format(Locale.getDefault(), "%.1f", value), fontSize = 16.sp, color = Color.White, fontWeight = FontWeight.Black)
    }
}

@Composable
fun TodayStepsCard(steps: Int, cal: Int, distanceKm: Double, activeMinutes: Int, onClick: () -> Unit, modifier: Modifier) {
    Card(modifier.clickable { onClick() }, colors = CardDefaults.cardColors(containerColor = SurfaceDark), border = BorderStroke(1.dp, Color(0xFF1E293B))) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Linh Khí Thiên Địa", fontSize = 10.sp, color = Color.Gray)
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(12.dp)) {
                val stepsFactor = remember(steps) { (steps / 10000f).coerceIn(0f, 1f) }
                Canvas(Modifier.size(100.dp)) {
                    drawCircle(CyanEnergy.copy(0.1f), style = Stroke(12f))
                    drawArc(CyanEnergy, -90f, 360f * stepsFactor, false, style = Stroke(12f))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Air, null, tint = CyanEnergy)
                    Text(if (steps > 0) steps.toString() else "--", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("Linh Tử", fontSize = 10.sp, color = Color.Gray)
                }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceAround) {
                MetricSmall(if (cal > 0) cal.toString() else "--", "Hỏa")
                MetricSmall(if (distanceKm > 0) String.format(Locale.getDefault(), "%.2f", distanceKm) else "--", "Lý")
                MetricSmall(if (activeMinutes > 0) activeMinutes.toString() else "--", "Khắc")
            }
        }
    }
}

@Composable
fun SleepMiniCard(sleepMinutes: Int, onClick: () -> Unit, modifier: Modifier) {
    Card(modifier.clickable { onClick() }, colors = CardDefaults.cardColors(containerColor = SurfaceDark)) {
        Column(Modifier.padding(12.dp)) {
            Text("Dưỡng Thần (Ngủ)", fontSize = 10.sp, color = Color.Gray)
            val (hours, mins) = remember(sleepMinutes) { (sleepMinutes / 60) to (sleepMinutes % 60) }
            Text(if (sleepMinutes > 0) "${hours}h ${mins}m" else "--h --m", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.height(40.dp).fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                repeat(15) {
                    val height = if (sleepMinutes > 0) remember { (20..40).random() }.dp else 0.dp
                    Box(Modifier.weight(1f).height(height).background(Color(0xFF818CF8).copy(alpha = 0.6f)))
                }
            }
        }
    }
}

@Composable
fun HeartRateCard(hr: Int, onClick: () -> Unit, modifier: Modifier) {
    Card(modifier.clickable { onClick() }, colors = CardDefaults.cardColors(containerColor = SurfaceDark)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Tâm Cảnh", fontSize = 10.sp, color = Color.Gray)
                Text(if (hr > 0) "$hr BPM" else "--", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = RedBlood)
            }
            Icon(Icons.Default.Favorite, null, tint = RedBlood, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
fun StressMiniCard(stress: Int, onClick: () -> Unit, modifier: Modifier) {
    Card(modifier.clickable { onClick() }, colors = CardDefaults.cardColors(containerColor = SurfaceDark)) {
        Column(Modifier.padding(12.dp)) {
            Text("Tâm Ma (Stress)", fontSize = 10.sp, color = Color.Gray)
            Text(if (stress > 0) "$stress" else "--", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFFA855F7))
            val desc = remember(stress) {
                when {
                    stress == 0 -> "Bình lặng"
                    stress < 30 -> "An yên"
                    stress < 60 -> "Xao động"
                    else -> "Nguy kịch"
                }
            }
            Text(desc, fontSize = 9.sp, color = Color.Gray)
        }
    }
}

@Composable
fun SPO2MiniCard(spo2: Int, onClick: () -> Unit, modifier: Modifier) {
    Card(modifier.clickable { onClick() }, colors = CardDefaults.cardColors(containerColor = SurfaceDark)) {
        Column(Modifier.padding(12.dp)) {
            Text("Linh Thức (SpO2)", fontSize = 10.sp, color = Color.Gray)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (spo2 > 0) "$spo2%" else "--%", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = CyanEnergy)
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Default.Waves, null, tint = CyanEnergy.copy(0.5f), modifier = Modifier.size(16.dp))
            }
            Text("Trạng thái: Ổn định", fontSize = 9.sp, color = Color.Gray)
        }
    }
}

@Composable
fun MetricSmall(value: String, unit: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(unit, fontSize = 8.sp, color = Color.Gray)
    }
}

@Composable
fun MenuIcon(icon: ImageVector, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(45.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.05f)).border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(24.dp), tint = GoldTien)
        }
        Text(label, color = Color.Gray, fontSize = 7.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
fun BottomNavBar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(80.dp)
            .background(BgDark.copy(0.95f))
            .border(1.dp, Color.White.copy(0.05f))
            .padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceAround, 
        verticalAlignment = Alignment.CenterVertically
    ) {
        BottomNavItem(Icons.Default.SelfImprovement, "Tu Luyện", selectedTab == 0, onClick = { onTabSelected(0) })
        BottomNavItem(Icons.Default.EmojiEvents, "Cảnh Giới", selectedTab == 1, onClick = { onTabSelected(1) })
        BottomNavItem(Icons.Default.Inventory2, "Túi Đồ", selectedTab == 2, onClick = { onTabSelected(2) })
        BottomNavItem(Icons.Default.QueryStats, "Thuộc Tính", selectedTab == 4, onClick = { onTabSelected(4) }) // Tab ảo cho Thuộc tính
        BottomNavItem(Icons.Default.Person, "Ta", selectedTab == 3, onClick = { onTabSelected(3) })
    }
}

@Composable
fun BottomNavItem(icon: ImageVector, label: String, selected: Boolean = false, onClick: () -> Unit = {}) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick() }
    ) {
        Icon(icon, null, tint = if(selected) GoldTien else Color.Gray)
        Text(label, fontSize = 9.sp, color = if(selected) GoldTien else Color.Gray)
    }
}
