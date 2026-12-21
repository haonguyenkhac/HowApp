package com.example.howapp.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.howapp.data.CultivationPath
import com.example.howapp.data.QiType
import com.example.howapp.data.WeatherInfo
import com.example.howapp.data.WeatherType
import com.example.howapp.ui.theme.*
import com.example.howapp.utils.RealmSystem
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private class OrbitParticleSeed(rng: Random) {
    val baseAngle: Float = rng.nextFloat() * (2f * PI.toFloat())
    val baseOrbitRatio: Float = 0.22f + rng.nextFloat() * 0.66f
    val tiltRatio: Float = 0.72f + rng.nextFloat() * 0.56f
    val radiusPx: Float = 1.6f + rng.nextFloat() * 2.8f
    val baseAlpha: Float = 0.2f + rng.nextFloat() * 0.65f
    val angularSpeed: Float = 0.5f + rng.nextFloat() * 1.7f
    val phase: Float = rng.nextFloat() * (2f * PI.toFloat())
}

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

    val particles = remember {
        val rng = Random(level.toLong() * 31L + 7919L)
        List(90) { OrbitParticleSeed(rng) }
    }

    val transition = rememberInfiniteTransition(label = "LinhCanAura")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isSyncing) 4500 else 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )
    val corePulse by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isSyncing) 800 else 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "corePulse"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val minDim = size.minDimension
        if (w <= 0f || h <= 0f || minDim <= 0f) return@Canvas

        val centerX = w * 0.5f
        val centerY = h * 0.5f
        val center = Offset(centerX, centerY)
        val maxOrbit = minDim * 0.45f
        val timeRad = phase * 2f * PI.toFloat()

        // Central subtle energy aura
        val coreRadius = (minDim * 0.14f) * corePulse
        drawCircle(
            color = themeColor.copy(alpha = 0.12f),
            radius = coreRadius * 1.4f,
            center = center
        )
        drawCircle(
            color = themeColor.copy(alpha = 0.06f),
            radius = coreRadius,
            center = center
        )

        // Expanding shockwaves while cultivating/syncing
        if (isSyncing) {
            val shockMaxR = minDim * 0.48f
            for (i in 0..2) {
                val p = (phase * 2f + i / 3f) % 1f
                val swR = p * shockMaxR
                val swAlpha = ((1f - p) * 0.25f).coerceIn(0f, 0.25f)
                drawCircle(
                    color = themeColor.copy(alpha = swAlpha),
                    radius = swR,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        // Orbiting Qi particles
        val speedBoost = if (isSyncing) 4f else 1f
        particles.forEach { p ->
            val angle = p.baseAngle + timeRad * p.angularSpeed * speedBoost
            val orbitFactor = if (isSyncing) {
                val inward = ((p.baseOrbitRatio - phase * 0.85f) % 0.88f + 0.88f) % 0.88f
                0.08f + inward
            } else {
                p.baseOrbitRatio
            }
            val r = maxOrbit * orbitFactor
            val px = centerX + cos(angle) * r
            val py = centerY + sin(angle) * r * p.tiltRatio
            val alpha = (p.baseAlpha * (0.6f + sin(timeRad * 2f + p.phase) * 0.4f)).coerceIn(0.05f, 0.95f)
            drawCircle(
                color = themeColor.copy(alpha = alpha),
                radius = p.radiusPx,
                center = Offset(px, py)
            )
            if (isSyncing) {
                drawCircle(
                    color = Color.White.copy(alpha = alpha * 0.45f),
                    radius = p.radiusPx * 0.6f,
                    center = Offset(centerX + (px - centerX) * 0.92f, centerY + (py - centerY) * 0.92f)
                )
            }
        }

        // Two outer rotating Qi arcs
        val ringRotation = phase * 360f
        val r1 = minDim * 0.34f
        drawArc(
            color = themeColor.copy(alpha = 0.35f),
            startAngle = ringRotation,
            sweepAngle = 240f,
            useCenter = false,
            topLeft = Offset(centerX - r1, centerY - r1),
            size = Size(r1 * 2f, r1 * 2f),
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
        )
        val r2 = minDim * 0.40f
        drawArc(
            color = themeColor.copy(alpha = 0.2f),
            startAngle = -ringRotation * 1.2f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(centerX - r2, centerY - r2),
            size = Size(r2 * 2f, r2 * 2f),
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

private data class WeatherVisual(val icon: ImageVector, val color: Color)

private fun weatherVisual(type: WeatherType?): WeatherVisual = when (type) {
    null -> WeatherVisual(Icons.Default.Cloud, Color.Gray)
    WeatherType.CLEAR -> WeatherVisual(Icons.Default.WbSunny, FireQiColor)
    WeatherType.PARTLY_CLOUDY -> WeatherVisual(Icons.Default.WbCloudy, WoodQiColor)
    WeatherType.OVERCAST -> WeatherVisual(Icons.Default.Cloud, EarthQiColor)
    WeatherType.FOG -> WeatherVisual(Icons.Default.BlurOn, Color.LightGray)
    WeatherType.DRIZZLE -> WeatherVisual(Icons.Default.Grain, WaterQiColor)
    WeatherType.RAIN -> WeatherVisual(Icons.Default.Umbrella, WaterQiColor)
    WeatherType.RAIN_SHOWER -> WeatherVisual(Icons.Default.Opacity, WaterQiColor)
    WeatherType.FREEZING_RAIN -> WeatherVisual(Icons.Default.AcUnit, WaterQiColor)
    WeatherType.SNOW -> WeatherVisual(Icons.Default.AcUnit, MetalQiColor)
    WeatherType.THUNDERSTORM -> WeatherVisual(Icons.Default.FlashOn, ChaosColor)
    WeatherType.HAILSTORM -> WeatherVisual(Icons.Default.FlashOn, DemonicColor)
    WeatherType.WINDY -> WeatherVisual(Icons.Default.Air, WoodQiColor)
}

@Composable
fun HeavenlyEyeSection(weather: WeatherInfo?) {
    val visual = weatherVisual(weather?.type)

    val infiniteTransition = rememberInfiniteTransition(label = "WeatherGlow")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.12f, targetValue = 0.32f,
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "glowAlpha"
    )

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.horizontalGradient(listOf(visual.color.copy(alpha = glowAlpha * 0.5f), Color.White.copy(alpha = 0.03f))))
            .border(1.dp, visual.color.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .background(visual.color.copy(alpha = glowAlpha), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(visual.icon, null, tint = visual.color, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        weather?.type?.label ?: "Cảm ứng thiên địa...",
                        color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold
                    )
                    if (weather != null) {
                        Spacer(Modifier.width(6.dp))
                        Text("${weather.temp.toInt()}°C", color = Color.Gray, fontSize = 11.sp)
                    }
                }
                Text(
                    weather?.type?.flavorText ?: "Linh khí hỗn loạn, chưa thể cảm ứng.",
                    color = visual.color, fontSize = 11.sp, maxLines = 2
                )
            }
        }

        if (weather != null) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val mult = weather.type.expMultiplier
                val multColor = when {
                    mult > 1.0f -> GreenLife
                    mult < 1.0f -> RedBlood.copy(alpha = 0.85f)
                    else -> Color.Gray
                }
                Icon(Icons.Default.AutoAwesome, null, tint = multColor, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    "Tu Luyện x${String.format(Locale.US, "%.2f", mult)}",
                    color = multColor, fontSize = 10.sp, fontWeight = FontWeight.Bold
                )

                weather.type.bonusStat?.let { key ->
                    Spacer(Modifier.width(10.dp))
                    Text("+${key.name}", color = GoldTien, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                weather.type.penaltyStat?.let { key ->
                    Spacer(Modifier.width(6.dp))
                    Text("-${key.name}", color = RedBlood.copy(alpha = 0.85f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }

                if (weather.precipitationChance > 0) {
                    Spacer(Modifier.width(10.dp))
                    Icon(Icons.Default.Opacity, null, tint = WaterQiColor, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("${weather.precipitationChance}%", color = WaterQiColor, fontSize = 10.sp)
                }
                if (weather.windSpeedKmh >= 20) {
                    Spacer(Modifier.width(10.dp))
                    Icon(Icons.Default.Air, null, tint = WoodQiColor, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("${weather.windSpeedKmh.toInt()}km/h", color = WoodQiColor, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
fun HeaderUserSection(name: String, level: Int, avatarUri: String, onHistoryClick: () -> Unit, onSyncSettingsClick: () -> Unit) {
    val infiniteTransition = rememberInfiniteTransition(label = "AvatarAura")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Restart),
        label = "rotation"
    )

    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(48.dp)
                .rotate(rotation)
                .background(
                    Brush.sweepGradient(listOf(GoldTien.copy(0.8f), Color.Transparent, GoldTien.copy(0.8f))),
                    CircleShape
                )
                .padding(1.5.dp)
                .rotate(-rotation)
                .clip(CircleShape),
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
            IconButton(onClick = onHistoryClick, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.History, null, tint = GoldTien)
            }
            IconButton(onClick = onSyncSettingsClick, modifier = Modifier.size(28.dp)) {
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
    val themeColor = when(path) {
        CultivationPath.ORTHODOX -> OrthodoxColor
        CultivationPath.DEMONIC -> DemonicColor
        CultivationPath.CHAOS -> ChaosColor
    }

    val progressTarget = if (expGoal <= 0 || !exp.toFloat().isFinite()) {
        0f
    } else {
        (exp.toFloat() / expGoal.coerceAtLeast(1)).coerceIn(0f, 1f)
    }
    
    val animatedProgress by animateFloatAsState(
        targetValue = progressTarget,
        animationSpec = tween(1500, easing = FastOutSlowInEasing),
        label = "animatedProgress"
    )

    // Chia hai vùng dứt khoát bằng Column: hình ở trên, chữ ở dưới.
    //
    // Bản trước xếp mọi thứ trong một Box rồi neo chữ vào BottomCenter, mà lại khai báo cứng
    // height(390.dp) trong khi chỗ gọi chỉ cấp 320.dp — thừa 70dp nên khối chữ bị đẩy đè lên
    // giữa mặt nhân vật. Column thì không thể chồng lấn, dù khung cao bao nhiêu.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .clickable { onSyncClick() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // --- VÙNG HÌNH: chiếm hết chỗ còn lại sau khi chữ đã lấy phần của nó ---
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {

            // Nền nhiều lớp vẽ trước tiên: trời, trăng, ba dãy núi thị sai, mây, sương, hoa bay.
            // Thiếu lớp này thì nhân vật như bị dán lên một mảng đen phẳng.
            CultivationBackdrop(path = path, modifier = Modifier.matchParentSize())

            // Bát quái trận làm nền, lùi ra sau và mờ đi để không tranh với nhân vật.
            TaiJiBaguaDisc(
                modifier = Modifier.fillMaxHeight(0.92f).aspectRatio(1f).alpha(0.35f),
                color = themeColor
            )

            LinhCanGdxVisualization(isSyncing, level, path, Modifier.matchParentSize())

            Starfield(Modifier.fillMaxSize())
            AscendingQiWisps(Modifier.fillMaxSize(), color = themeColor, isSyncing = isSyncing)

            // Vòng tiến trình tu vi, hugging sát nhân vật.
            //
            // Ba con số dưới đây đều đã hạ so với bản trước, vì ở mức tiến trình cao vòng này
            // biến thành một vệt đậm cắt ngang khung và đè lên các nút hai bên: bán kính thu
            // vào để không chạm nút, nét mảnh lại và làm mờ để nó là **viền** quanh nhân vật
            // chứ không phải một cung đồ hoạ tranh chú ý với chính nhân vật.
            CircularProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.fillMaxHeight(0.66f).aspectRatio(1f).alpha(0.55f),
                color = themeColor,
                strokeWidth = 2.dp,
                trackColor = Color.White.copy(alpha = 0.06f)
            )

            // Nhân vật: tạo hình riêng theo từng con đường tu hành.
            CultivatorFigure(
                path = path,
                isSyncing = isSyncing,
                modifier = Modifier.fillMaxHeight(0.78f).aspectRatio(1f)
            )
        }

        // --- VÙNG CHỮ: cao vừa đủ nội dung, không bao giờ bị hình lấn vào ---
        Column(
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val percent = remember(animatedProgress) { (animatedProgress * 100).toInt() }

            // Tên Cảnh Giới Tu Luyện.
            //
            // Dùng font có chân: các game tu tiên vẽ tay đều đặt tiêu đề bằng thư pháp hoặc
            // font có chân, còn sans-serif mặc định của hệ thống cho cảm giác app tiện ích.
            // FontFamily.Serif là font hệ thống nên không tốn dung lượng và có đủ dấu tiếng Việt.
            Text(
                text = RealmSystem.getFullRealmName(level),
                color = Color.White,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Serif,
                letterSpacing = 1.5.sp
            )

            Spacer(Modifier.height(4.dp))

            // Thanh Tiến Trình EXP — vệt sáng chỉ quét khi đang luyện hoá, để lúc đó nổi bật hơn.
            val shimmer = rememberShimmerBrush(baseColor = themeColor, active = isSyncing)
            Box(
                modifier = Modifier
                    .width(220.dp)
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .border(1.dp, themeColor.copy(alpha = 0.4f), RoundedCornerShape(5.dp)),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(animatedProgress)
                        .background(
                            if (isSyncing) shimmer
                            else Brush.horizontalGradient(
                                listOf(themeColor.copy(alpha = 0.6f), themeColor)
                            )
                        )
                )
            }

            Spacer(Modifier.height(3.dp))

            // Số EXP đặt **ngoài** thanh, không nhồi vào trong.
            // Nhồi vào trong thì chiều cao chữ phụ thuộc cỡ chữ hệ thống: máy đặt cỡ chữ lớn là
            // chữ vượt quá thanh và bị cắt ngang — đúng lỗi thấy trên máy thật.
            Text(
                text = "${animatedCountText(exp)} / ${String.format(Locale.getDefault(), "%,d", expGoal)}  ($percent%)",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.height(4.dp))

            // Tốc Độ Tu Luyện & Chu Thiên
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Tốc Độ Tu Luyện: ${(heartRate * 1.5f).toInt() / 10f}/Chu Thiên",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.width(4.dp))
                if (isSyncing) {
                    CircularProgressIndicator(modifier = Modifier.size(10.dp), color = themeColor, strokeWidth = 1.5.dp)
                }
            }

            Spacer(Modifier.height(2.dp))

            // Lực chiến — nảy một nhịp mỗi lần đột phá cảnh giới, không cần thêm chữ báo hiệu.
            val combatPower = remember(exp, level) { (exp * 0.5 + level * 1000).toInt() }
            val powerBump = rememberBumpScale(level)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Lực chiến: ", color = Color.Gray, fontSize = 10.sp)
                Text(
                    animatedCountText(combatPower),
                    color = GoldTien,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.graphicsLayer { scaleX = powerBump; scaleY = powerBump }
                )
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
    val safeMax = max.coerceAtLeast(1)
    val progress = remember(value, safeMax) { (value.toFloat() / safeMax).coerceIn(0f, 1f) }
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
    val progress = if (max <= 0f || !current.isFinite() || !max.isFinite()) 0f else (current / max).coerceIn(0f, 1f)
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
fun TuLuyenButtonArea(
    onSyncClick: () -> Unit,
    onTamMaClick: () -> Unit = {},
    isSyncing: Boolean = false
) {
    val infiniteTransition = rememberInfiniteTransition(label = "ButtonPulse")
    val scale by infiniteTransition.animateFloat(
        initialValue = 1f, targetValue = 1.04f,
        animationSpec = infiniteRepeatable(animation = tween(1200, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse),
        label = "pulse"
    )

    // Phản hồi khi nhấn, nhân vào nhịp đập nền để hai chuyển động không triệt tiêu nhau.
    val pressInteraction = remember { MutableInteractionSource() }
    val isPressed by pressInteraction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
        label = "syncPress"
    )

    val shimmerOffset by infiniteTransition.animateFloat(
        initialValue = -1f, targetValue = 2f,
        animationSpec = infiniteRepeatable(animation = tween(2500, easing = LinearEasing), repeatMode = RepeatMode.Restart),
        label = "shimmer"
    )

    val buttonBrush = Brush.horizontalGradient(
        0f to GoldTien.copy(0.75f),
        (shimmerOffset.coerceIn(0f, 1f)) to Color.White.copy(0.85f),
        1f to GoldTien.copy(0.45f)
    )

    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth(0.85f)
                .height(82.dp)
                .graphicsLayer {
                    scaleX = scale * pressScale
                    scaleY = scale * pressScale
                }
                .clip(RoundedCornerShape(41.dp))
                .background(buttonBrush)
                .border(2.dp, GoldTien, RoundedCornerShape(41.dp))
                .clickable(
                    interactionSource = pressInteraction,
                    indication = null,
                    enabled = !isSyncing
                ) { onSyncClick() },
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (isSyncing) "Đang Luyện Hoá..." else "Vận Công Luyện Khí",
                    color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black
                )
                Text(
                    if (isSyncing) "Chân khí đang chuyển vận, chớ ngắt giữa dòng"
                    else "Luyện hóa linh khí thu thập được",
                    color = Color.White.copy(0.85f), fontSize = 11.sp, fontWeight = FontWeight.Medium
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // Tâm Ma sinh ra từ stress, nên nút này dẫn tới đúng chỗ xem stress đang thế nào.
            Button(
                onClick = onTamMaClick,
                modifier = Modifier.weight(1f).height(46.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, PurpleQi.copy(0.4f)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.FlashOn, null, tint = PurpleQi, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("Soi Chiếu", fontSize = 8.sp, color = Color.Gray)
                    Text("Tâm Ma", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }

            // Công Pháp chưa được xây dựng. Hiển thị trạng thái khoá rõ ràng thay vì một nút
            // trông bấm được nhưng không làm gì — nút giả gây mất tin tưởng nhanh hơn là
            // thừa nhận tính năng chưa có.
            Button(
                onClick = {},
                enabled = false,
                modifier = Modifier.weight(1f).height(46.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SurfaceDark,
                    disabledContainerColor = SurfaceDark.copy(0.5f)
                ),
                border = BorderStroke(1.dp, Color.White.copy(0.12f)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Lock, null, tint = Color.Gray, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("Chưa khai mở", fontSize = 8.sp, color = Color.Gray)
                    Text("Công Pháp", fontSize = 12.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                }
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
            Spacer(Modifier.height(10.dp))
            val ratio = (sleepMinutes / 480f).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = Color(0xFF818CF8),
                trackColor = Color(0xFF818CF8).copy(alpha = 0.16f)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (sleepMinutes > 0) "${(ratio * 100).toInt()}% mục tiêu 8h" else "Chưa có dữ liệu",
                fontSize = 9.sp,
                color = Color.Gray
            )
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
            Text("Căng thẳng (HR nghỉ)", fontSize = 10.sp, color = Color.Gray)
            Text(if (stress > 0) "$stress" else "--", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFFA855F7))
            val desc = remember(stress) {
                when {
                    stress == 0 -> "Chưa có dữ liệu"
                    stress < 30 -> "An yên"
                    stress < 60 -> "Xao động"
                    else -> "Căng cao"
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
fun MenuIcon(icon: ImageVector, label: String, onClick: (() -> Unit)? = null) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(45.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.05f)).border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(8.dp)).let { if (onClick != null) it.clickable { onClick() } else it }, contentAlignment = Alignment.Center) {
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
    Surface(
        modifier = modifier,
        color = BgDark.copy(0.96f),
        tonalElevation = 8.dp,
        border = BorderStroke(1.dp, Color.White.copy(0.06f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(68.dp)
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomNavItem(Icons.Default.SelfImprovement, "Tu Luyện", selectedTab == 0, Modifier.weight(1f), onClick = { onTabSelected(0) })
            BottomNavItem(Icons.Default.EmojiEvents, "Cảnh Giới", selectedTab == 1, Modifier.weight(1f), onClick = { onTabSelected(1) })
            BottomNavItem(Icons.Default.Inventory2, "Túi Đồ", selectedTab == 2, Modifier.weight(1f), onClick = { onTabSelected(2) })
            BottomNavItem(Icons.Default.Explore, "Bản Đồ", selectedTab == 5, Modifier.weight(1f), onClick = { onTabSelected(5) })
            BottomNavItem(Icons.Default.QueryStats, "Thuộc Tính", selectedTab == 4, Modifier.weight(1f), onClick = { onTabSelected(4) })
            BottomNavItem(Icons.Default.Person, "Ta", selectedTab == 3, Modifier.weight(1f), onClick = { onTabSelected(3) })
        }
    }
}

@Composable
fun BottomNavItem(icon: ImageVector, label: String, selected: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit = {}) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "navScale"
    )

    val iconColor by animateColorAsState(
        targetValue = if (selected) GoldTien else Color.Gray,
        animationSpec = tween(300),
        label = "navColor"
    )

    val pillAlpha by animateFloatAsState(
        targetValue = if (selected) 0.18f else 0f,
        animationSpec = tween(300),
        label = "pillAlpha"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(GoldTien.copy(alpha = pillAlpha))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = iconColor, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            fontSize = 9.sp,
            color = iconColor,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            softWrap = false,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@Composable
fun DailyStreakCard(
    streakDays: Int,
    steps: Int,
    sleepMinutes: Int,
    goalMetToday: Boolean,
    claimableQuestCount: Int,
    onClick: () -> Unit
) {
    val stepGoal = com.example.howapp.utils.DailyStreakHelper.DAILY_STEP_GOAL
    val sleepGoal = com.example.howapp.utils.DailyStreakHelper.DAILY_SLEEP_GOAL_MINUTES
    val stepRatio = (steps.toFloat() / stepGoal).coerceIn(0f, 1f)
    val sleepRatio = (sleepMinutes.toFloat() / sleepGoal).coerceIn(0f, 1f)
    val accent = if (goalMetToday) GreenLife else GoldTien

    Surface(
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .fillMaxWidth()
            .clickable { onClick() },
        color = SurfaceDark,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = if (goalMetToday) 0.55f else 0.25f))
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (goalMetToday) Icons.Default.CheckCircle else Icons.Default.LocalFireDepartment,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (streakDays > 0) "Chuỗi $streakDays ngày" else "Mục tiêu ngày",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = if (claimableQuestCount > 0) "Nhận $claimableQuestCount thưởng ›" else "Nhật Khoá ›",
                    color = if (claimableQuestCount > 0) GoldTien else CyanEnergy,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Bước: $steps/$stepGoal",
                        color = Color.Gray,
                        fontSize = 9.sp
                    )
                    Spacer(Modifier.height(3.dp))
                    LinearProgressIndicator(
                        progress = { stepRatio },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                        color = CyanEnergy,
                        trackColor = CyanEnergy.copy(alpha = 0.16f)
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Ngủ: ${sleepMinutes / 60}h${sleepMinutes % 60}p/7h",
                        color = Color.Gray,
                        fontSize = 9.sp
                    )
                    Spacer(Modifier.height(3.dp))
                    LinearProgressIndicator(
                        progress = { sleepRatio },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                        color = Color(0xFF818CF8),
                        trackColor = Color(0xFF818CF8).copy(alpha = 0.16f)
                    )
                }
            }
        }
    }
}
