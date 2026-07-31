package com.example.howapp.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.howapp.ui.theme.GoldTien
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

data class StarData(
    val basePos: Offset,
    val size: Float,
    val phaseOffset: Float,
    val speed: Float
)

@Composable
fun Starfield(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "Starfield")
    val stars = remember {
        List(90) {
            StarData(
                basePos = Offset(Random.nextFloat(), Random.nextFloat()),
                size = 0.8f + Random.nextFloat() * 2.2f,
                phaseOffset = Random.nextFloat() * (Math.PI.toFloat() * 2f),
                speed = 0.5f + Random.nextFloat() * 1.5f
            )
        }
    }
    
    val time by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = Math.PI.toFloat() * 20f,
        animationSpec = infiniteRepeatable(
            animation = tween(40000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "time"
    )

    Canvas(modifier = modifier) {
        stars.forEach { star ->
            // Individual twinkle phase
            val alpha = (0.2f + 0.6f * sin(time * star.speed + star.phaseOffset)).coerceIn(0.1f, 0.9f)
            // Floating vertical motion (Linh Tử bay bổng)
            val yOffset = ((star.basePos.y - (time * 0.015f * star.speed)) % 1f + 1f) % 1f
            val center = Offset(star.basePos.x * size.width, yOffset * size.height)

            drawCircle(
                color = Color.White.copy(alpha = alpha),
                radius = star.size,
                center = center
            )
            // Glowing halo for larger stars
            if (star.size > 2.0f) {
                drawCircle(
                    color = GoldTien.copy(alpha = alpha * 0.3f),
                    radius = star.size * 2.2f,
                    center = center,
                    blendMode = BlendMode.Screen
                )
            }
        }
    }
}

// =========================================================================
// NHẤT NIỆM TIÊU DAO (OVERMORTAL) STYLE EFFECTS & VISUALS
// =========================================================================

/**
 * BÁT QUÁI ÂM DƯƠNG TRẬN - Trận đồ xoay ở bầu trời phía trên (Đúng phong cách Nhất Niệm Tiêu Dao)
 */
@Composable
fun TaiJiBaguaDisc(
    modifier: Modifier = Modifier,
    color: Color = Color(0xFF64DFDF)
) {
    val infiniteTransition = rememberInfiniteTransition(label = "TaiJiRotation")
    
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(36000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    val counterRotation by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(24000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "counterRotation"
    )

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2, size.height / 2)
        val radius = size.minDimension / 2

        // 1. Vòng tròn ngoài nền mờ
        drawCircle(
            color = Color.Black.copy(alpha = 0.35f),
            radius = radius,
            center = center
        )

        // 2. Vòng hoa văn Bát Quái xoay
        rotate(rotation, pivot = center) {
            // Vòng viền kép ngoài
            drawCircle(
                color = color.copy(alpha = 0.35f),
                radius = radius * 0.95f,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )
            drawCircle(
                color = color.copy(alpha = 0.2f),
                radius = radius * 0.88f,
                center = center,
                style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 12f)))
            )

            // 12 điểm Âm Dương / Thái Cực quanh viền
            val count = 12
            for (i in 0 until count) {
                val angle = i * (360f / count)
                val rad = Math.toRadians(angle.toDouble())
                val dotCenter = Offset(
                    (center.x + cos(rad) * radius * 0.82f).toFloat(),
                    (center.y + sin(rad) * radius * 0.82f).toFloat()
                )
                // Vòng Âm Dương nhỏ
                drawCircle(
                    color = color.copy(alpha = 0.7f),
                    radius = 5.dp.toPx(),
                    center = dotCenter,
                    style = Stroke(width = 1.dp.toPx())
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.8f),
                    radius = 2.dp.toPx(),
                    center = Offset(dotCenter.x, dotCenter.y - 1.5.dp.toPx())
                )
                drawCircle(
                    color = color.copy(alpha = 0.9f),
                    radius = 2.dp.toPx(),
                    center = Offset(dotCenter.x, dotCenter.y + 1.5.dp.toPx())
                )
            }
        }

        // 3. Vòng Cá Song Ngư / Thái Cực ngược chiều xoay
        rotate(counterRotation, pivot = center) {
            drawCircle(
                color = color.copy(alpha = 0.25f),
                radius = radius * 0.65f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )

            // Vẽ cặp Song Ngư / Nét phượng hoàng xoay nhẹ ở giữa
            val fishPath = Path().apply {
                moveTo(center.x, center.y - radius * 0.55f)
                cubicTo(
                    center.x + radius * 0.35f, center.y - radius * 0.45f,
                    center.x + radius * 0.35f, center.y + radius * 0.15f,
                    center.x, center.y + radius * 0.55f
                )
                cubicTo(
                    center.x - radius * 0.25f, center.y + radius * 0.25f,
                    center.x - radius * 0.25f, center.y - radius * 0.25f,
                    center.x, center.y - radius * 0.55f
                )
            }
            drawPath(
                path = fishPath,
                color = color.copy(alpha = 0.15f)
            )
            drawPath(
                path = fishPath,
                color = color.copy(alpha = 0.5f),
                style = Stroke(width = 1.5.dp.toPx())
            )
        }
    }
}

/**
 * LINH KHÍ THĂNG HOA - Dòng linh khí và làn sương nhẹ bay từ dưới lên
 */
@Composable
fun AscendingQiWisps(
    modifier: Modifier = Modifier,
    color: Color = Color(0xFF64DFDF),
    isSyncing: Boolean = false
) {
    val infiniteTransition = rememberInfiniteTransition(label = "QiAscent")
    
    val time by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isSyncing) 2500 else 6000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "time"
    )

    val wisps = remember {
        List(18) {
            Triple(
                Random.nextFloat(), // X offset
                0.3f + Random.nextFloat() * 0.7f, // speed scale
                Random.nextFloat() * 40f + 30f // length
            )
        }
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Sương linh khí đáy
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to color.copy(alpha = 0.25f),
                0.7f to color.copy(alpha = 0.08f),
                1.0f to Color.Transparent,
                center = Offset(w / 2, h * 0.85f),
                radius = w * 0.6f
            ),
            radius = w * 0.6f,
            center = Offset(w / 2, h * 0.85f)
        )

        // Các tia linh khí bốc lên
        wisps.forEach { (xRatio, speed, wispLen) ->
            val startX = xRatio * w
            val progress = (time * speed + xRatio) % 1.0f
            val startY = h * (1.0f - progress * 0.85f)
            val endY = startY - wispLen
            val alpha = (sin(progress * Math.PI).toFloat() * 0.6f).coerceIn(0f, 0.7f)

            drawLine(
                brush = Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.5f to color.copy(alpha = alpha),
                    1.0f to Color.Transparent,
                    startY = startY,
                    endY = endY
                ),
                start = Offset(startX, startY),
                end = Offset(startX, endY),
                strokeWidth = (1.5.dp.toPx() * (if (isSyncing) 1.8f else 1.0f)),
                cap = StrokeCap.Round
            )
        }
    }
}

/**
 * NHÂN VẬT TỌA THIỀN & ĐAN ĐIỀN LINH CẦU - Vẽ hình ảnh Tu Sĩ ngồi xếp bằng tĩnh tọa tu luyện
 */
@Composable
fun MeditatingCultivator(
    modifier: Modifier = Modifier,
    themeColor: Color = Color(0xFF64DFDF),
    isSyncing: Boolean = false
) {
    val infiniteTransition = rememberInfiniteTransition(label = "CultivatorPulse")
    
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val orbRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbRotation"
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2
            val cy = h * 0.52f

            // --- 1. LÓT ĐỆM TỌA THIỀN & LINH TRÌ SƯƠNG MÙ ---
            drawOval(
                brush = Brush.radialGradient(
                    0.0f to themeColor.copy(alpha = 0.35f),
                    0.6f to themeColor.copy(alpha = 0.12f),
                    1.0f to Color.Transparent,
                    center = Offset(cx, cy + 65.dp.toPx()),
                    radius = 90.dp.toPx()
                ),
                topLeft = Offset(cx - 90.dp.toPx(), cy + 45.dp.toPx()),
                size = androidx.compose.ui.geometry.Size(180.dp.toPx(), 40.dp.toPx())
            )

            // --- 2. BÀN TỌA / ÁO DÀI TU SĨ (STYLIZED XIANXIA ROBES) ---
            val skinColor = Color(0xFFFDE2D1)
            val hairColor = Color(0xFF1E2022)
            val robeColor = Color(0xFFF8FAF9) // Áo trắng bạch y
            val robeTrim = themeColor.copy(alpha = 0.85f)

            // Chân xếp bằng (Lotus posture base)
            val lapPath = Path().apply {
                moveTo(cx - 70.dp.toPx(), cy + 55.dp.toPx())
                cubicTo(
                    cx - 50.dp.toPx(), cy + 30.dp.toPx(),
                    cx - 20.dp.toPx(), cy + 45.dp.toPx(),
                    cx, cy + 48.dp.toPx()
                )
                cubicTo(
                    cx + 20.dp.toPx(), cy + 45.dp.toPx(),
                    cx + 50.dp.toPx(), cy + 30.dp.toPx(),
                    cx + 70.dp.toPx(), cy + 55.dp.toPx()
                )
                cubicTo(
                    cx + 40.dp.toPx(), cy + 70.dp.toPx(),
                    cx - 40.dp.toPx(), cy + 70.dp.toPx(),
                    cx - 70.dp.toPx(), cy + 55.dp.toPx()
                )
            }
            drawPath(lapPath, color = Color(0xFF2C3E50)) // Vạt váy tối
            drawPath(lapPath, color = robeTrim, style = Stroke(width = 2.dp.toPx()))

            // Thân áo rộng & Tay áo thụng (Sleeves)
            val torsoPath = Path().apply {
                moveTo(cx, cy - 25.dp.toPx()) // Cổ áo
                lineTo(cx - 28.dp.toPx(), cy - 15.dp.toPx()) // Vai trái
                cubicTo(
                    cx - 65.dp.toPx(), cy + 10.dp.toPx(),
                    cx - 60.dp.toPx(), cy + 45.dp.toPx(),
                    cx - 30.dp.toPx(), cy + 42.dp.toPx()
                ) // Tay áo trái rủ
                lineTo(cx, cy + 35.dp.toPx()) // Eo đan điền
                lineTo(cx + 30.dp.toPx(), cy + 42.dp.toPx())
                cubicTo(
                    cx + 60.dp.toPx(), cy + 45.dp.toPx(),
                    cx + 65.dp.toPx(), cy + 10.dp.toPx(),
                    cx + 28.dp.toPx(), cy - 15.dp.toPx()
                ) // Tay áo phải rủ
                close()
            }
            drawPath(torsoPath, color = robeColor)
            drawPath(torsoPath, color = Color.DarkGray.copy(alpha = 0.3f), style = Stroke(width = 1.5.dp.toPx()))

            // Viền cổ áo Chữ V (V-neck inner collar)
            val collarPath = Path().apply {
                moveTo(cx - 15.dp.toPx(), cy - 18.dp.toPx())
                lineTo(cx, cy + 5.dp.toPx())
                lineTo(cx + 15.dp.toPx(), cy - 18.dp.toPx())
            }
            drawPath(collarPath, color = skinColor)
            drawPath(collarPath, color = robeTrim, style = Stroke(width = 2.dp.toPx()))

            // --- 3. KHIẾU ĐẦU / BÚI TÓC TU SĨ (HEAD & HAIR BUN) ---
            val headRadius = 14.dp.toPx()
            val headCenter = Offset(cx, cy - 38.dp.toPx())

            // Cổ
            drawRect(
                color = skinColor,
                topLeft = Offset(cx - 5.dp.toPx(), cy - 26.dp.toPx()),
                size = androidx.compose.ui.geometry.Size(10.dp.toPx(), 12.dp.toPx())
            )

            // Búi tóc trên đỉnh (Hair bun / Tỉa búi)
            drawCircle(
                color = hairColor,
                radius = 7.dp.toPx(),
                center = Offset(cx, cy - 56.dp.toPx())
            )
            // Trâm cài tóc / Dây buộc đỏ
            drawLine(
                color = GoldTien,
                start = Offset(cx - 10.dp.toPx(), cy - 56.dp.toPx()),
                end = Offset(cx + 10.dp.toPx(), cy - 56.dp.toPx()),
                strokeWidth = 2.dp.toPx()
            )

            // Đầu & Tóc rủ
            drawCircle(color = skinColor, radius = headRadius, center = headCenter)

            // Mái tóc rủ ôm mặt
            val hairPath = Path().apply {
                moveTo(cx - headRadius, headCenter.y)
                cubicTo(
                    cx - headRadius, headCenter.y - headRadius * 1.2f,
                    cx + headRadius, headCenter.y - headRadius * 1.2f,
                    cx + headRadius, headCenter.y
                )
                cubicTo(
                    cx + headRadius * 0.8f, headCenter.y - headRadius * 0.4f,
                    cx - headRadius * 0.8f, headCenter.y - headRadius * 0.4f,
                    cx - headRadius, headCenter.y
                )
            }
            drawPath(hairPath, color = hairColor)

            // Lông mày & Mắt nhắm tĩnh tọa (Serene closed eyes)
            val eyeY = headCenter.y + 1.dp.toPx()
            drawLine(
                color = hairColor,
                start = Offset(cx - 8.dp.toPx(), eyeY),
                end = Offset(cx - 2.dp.toPx(), eyeY + 1.dp.toPx()),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = hairColor,
                start = Offset(cx + 2.dp.toPx(), eyeY + 1.dp.toPx()),
                end = Offset(cx + 8.dp.toPx(), eyeY),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )

            // --- 4. ĐAN ĐIỀN LINH CẦU (GLOWING DANTIAN QI ORB) ---
            val dantianCenter = Offset(cx, cy + 18.dp.toPx())
            val orbRadius = 22.dp.toPx() * (if (isSyncing) pulseScale * 1.15f else pulseScale)

            // Halo bùng nổ xung quanh
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to Color.White.copy(alpha = 0.9f),
                    0.3f to themeColor.copy(alpha = 0.8f),
                    0.7f to themeColor.copy(alpha = 0.3f),
                    1.0f to Color.Transparent,
                    center = dantianCenter,
                    radius = orbRadius * 1.8f
                ),
                radius = orbRadius * 1.8f,
                center = dantianCenter,
                blendMode = BlendMode.Screen
            )

            // Vòng Bát quái thu nhỏ quanh Đan Điền
            rotate(orbRotation, pivot = dantianCenter) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.8f),
                    radius = orbRadius * 1.1f,
                    center = dantianCenter,
                    style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                )
            }
        }

        // Biểu tượng Nội Đan ở lõi Linh Cầu
        Box(
            modifier = Modifier
                .size(36.dp)
                .offset(y = 18.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(listOf(Color.White, themeColor))
                )
                .border(1.5.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "☯",
                color = Color.Black,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun EnergyVortexEffect(
    modifier: Modifier = Modifier,
    color: Color = GoldTien,
    intensity: Float = 1f,
    rayCount: Int = 14
) {
    val infiniteTransition = rememberInfiniteTransition(label = "EnergyVortex")
    
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween((12000 / intensity).toInt().coerceAtLeast(3000), easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "vortexRotation"
    )

    val counterRotation by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween((18000 / intensity).toInt().coerceAtLeast(4000), easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "vortexCounterRotation"
    )

    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "vortexPulse"
    )

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2, size.height / 2)
        val radius = (size.minDimension / 2) * pulse
        
        // 1. Soft outer halo gradient ring
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to Color.Transparent,
                0.55f to color.copy(alpha = 0.08f * intensity.coerceAtMost(1.5f)),
                0.85f to color.copy(alpha = 0.22f * intensity.coerceAtMost(1.5f)),
                1.0f to Color.Transparent,
                center = center,
                radius = radius
            ),
            radius = radius,
            center = center
        )

        // 2. Soft rotating curved energy arcs (instead of harsh straight spokes)
        rotate(rotation, pivot = center) {
            val arcCount = 6
            val sweep = 45f
            for (i in 0 until arcCount) {
                val startAngle = i * (360f / arcCount)
                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to Color.Transparent,
                        0.5f to color.copy(alpha = 0.35f * intensity.coerceAtMost(1.5f)),
                        1.0f to Color.Transparent,
                        center = center
                    ),
                    startAngle = startAngle,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(center.x - radius * 0.88f, center.y - radius * 0.88f),
                    size = androidx.compose.ui.geometry.Size(radius * 1.76f, radius * 1.76f),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        // 3. Counter-rotating delicate inner ring arc
        rotate(counterRotation, pivot = center) {
            drawArc(
                color = color.copy(alpha = 0.25f),
                startAngle = 0f,
                sweepAngle = 210f,
                useCenter = false,
                topLeft = Offset(center.x - radius * 0.7f, center.y - radius * 0.7f),
                size = androidx.compose.ui.geometry.Size(radius * 1.4f, radius * 1.4f),
                style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 12f)))
            )
        }

        // 4. Subtle ambient inner glow (dark-centered for high text legibility)
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to Color.Transparent,
                0.7f to color.copy(alpha = 0.12f),
                1.0f to Color.Transparent,
                center = center,
                radius = radius * 0.6f
            ),
            radius = radius * 0.6f,
            center = center
        )
    }
}

@Composable
fun ParticleField(modifier: Modifier = Modifier, particleCount: Int = 30, color: Color = GoldTien) {
    val infiniteTransition = rememberInfiniteTransition(label = "Particles")
    
    val particles = remember {
        List(particleCount) {
            ParticleData(
                angle = Random.nextFloat() * 360f,
                radius = 0.15f + Random.nextFloat() * 0.65f, 
                speed = 0.3f + Random.nextFloat() * 0.8f,
                size = 1.5f + Random.nextFloat() * 4.5f,
                opacity = 0.4f + Random.nextFloat() * 0.5f
            )
        }
    }

    val animationProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(10000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "progress"
    )

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2, size.height / 2)
        val maxRadius = size.minDimension / 2
        
        particles.forEach { particle ->
            val currentAngle = particle.angle + (animationProgress * 360f * particle.speed)
            val rad = Math.toRadians(currentAngle.toDouble())
            
            val x = center.x + (particle.radius * maxRadius * cos(rad)).toFloat()
            val y = center.y + (particle.radius * maxRadius * sin(rad)).toFloat()
            
            val sparkle = 0.5f + 0.5f * sin(animationProgress * Math.PI * 25 * particle.speed).toFloat()
            
            drawCircle(
                color = color.copy(alpha = (particle.opacity * sparkle).coerceIn(0f, 1f)),
                radius = particle.size,
                center = Offset(x, y),
                blendMode = BlendMode.Screen
            )
        }
    }
}

data class ParticleData(
    val angle: Float,
    val radius: Float,
    val speed: Float,
    val size: Float,
    val opacity: Float
)

@Composable
fun PulsatingGlow(modifier: Modifier = Modifier, heartRate: Int = 70, color: Color = GoldTien) {
    val pulseDuration = (60000 / heartRate.coerceAtLeast(40)).coerceIn(400, 1500)
    
    val infiniteTransition = rememberInfiniteTransition(label = "Glow")
    val scale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(pulseDuration / 2, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )
    
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(
            animation = tween(pulseDuration / 2, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2, size.height / 2)
        val radius = (size.minDimension / 2) * scale
        
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to color.copy(alpha = alpha),
                0.5f to color.copy(alpha = alpha * 0.4f),
                1.0f to Color.Transparent,
                center = center,
                radius = radius
            ),
            radius = radius,
            center = center,
            blendMode = BlendMode.Screen
        )
    }
}

@Composable
fun BreakthroughEffect(realmName: String, onDismiss: () -> Unit) {
    var isVisible by remember { mutableStateOf(false) }
    
    LaunchedEffect(Unit) {
        isVisible = true
    }

    val scaleState by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0.4f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "entranceScale"
    )

    val alphaState by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = tween(500),
        label = "entranceAlpha"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "BreakthroughHalo")
    val haloRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "haloRotation"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.92f * alphaState))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Starfield(Modifier.fillMaxSize())
        ParticleField(Modifier.fillMaxSize(), particleCount = 60, color = GoldTien)

        Box(
            modifier = Modifier
                .scale(scaleState)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            // Halo rays background
            Canvas(modifier = Modifier.size(380.dp).graphicsLayer { rotationZ = haloRotation }) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(GoldTien.copy(alpha = 0.6f), Color.Transparent),
                        radius = size.minDimension / 2
                    )
                )
                for (i in 0 until 12) {
                    val angle = i * 30f
                    val rad = Math.toRadians(angle.toDouble())
                    val end = Offset(
                        (size.width / 2 + cos(rad) * size.width / 2).toFloat(),
                        (size.height / 2 + sin(rad) * size.height / 2).toFloat()
                    )
                    drawLine(
                        color = GoldTien.copy(alpha = 0.3f),
                        start = Offset(size.width / 2, size.height / 2),
                        end = end,
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF1E1B18).copy(alpha = 0.95f))
                    .border(2.dp, GoldTien.copy(alpha = 0.8f), RoundedCornerShape(24.dp))
                    .padding(32.dp)
            ) {
                Text(
                    "CHÚC MỪNG ĐẠO HỮU",
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Light,
                    letterSpacing = 4.sp
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "ĐỘT PHÁ THÀNH CÔNG",
                    color = GoldTien,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.sp
                )
                Spacer(Modifier.height(20.dp))
                Surface(
                    color = GoldTien,
                    shape = RoundedCornerShape(8.dp),
                    shadowElevation = 12.dp
                ) {
                    Text(
                        realmName,
                        color = Color.Black,
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 10.dp),
                        fontWeight = FontWeight.Black,
                        fontSize = 22.sp
                    )
                }
                Spacer(Modifier.height(32.dp))
                Text(
                    "Chạm để tiếp tục hành trình",
                    color = Color.Gray,
                    fontSize = 12.sp
                )
            }
        }
    }
}

