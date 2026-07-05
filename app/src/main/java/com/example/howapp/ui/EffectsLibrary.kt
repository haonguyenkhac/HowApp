package com.example.howapp.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.howapp.ui.theme.GoldTien
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate

@Composable
fun Starfield(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "Starfield")
    val stars = remember {
        List(80) {
            Offset(Random.nextFloat(), Random.nextFloat()) to (0.1f + Random.nextFloat() * 1.8f)
        }
    }
    
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(3000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "starAlpha"
    )

    Canvas(modifier = modifier) {
        stars.forEach { (pos, starSize) ->
            drawCircle(
                color = Color.White.copy(alpha = alpha),
                radius = starSize,
                center = Offset(pos.x * size.width, pos.y * size.height)
            )
        }
    }
}

@Composable
fun EnergyVortexEffect(
    modifier: Modifier = Modifier,
    color: Color = GoldTien,
    intensity: Float = 1f, // 1.0 normally, 2.0+ during sync
    rayCount: Int = 12
) {
    val infiniteTransition = rememberInfiniteTransition(label = "EnergyVortex")
    
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween((5000 / intensity).toInt(), easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "vortexRotation"
    )

    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "vortexPulse"
    )

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2, size.height / 2)
        val radius = (size.minDimension / 2) * pulse
        
        rotate(rotation) {
            for (i in 0 until rayCount) {
                val angle = (i * 360f / rayCount)
                val rad = Math.toRadians(angle.toDouble())
                val endOffset = Offset(
                    center.x + (radius * cos(rad)).toFloat(),
                    center.y + (radius * sin(rad)).toFloat()
                )
                
                // Draw energy ray
                drawLine(
                    brush = Brush.linearGradient(
                        0f to color.copy(alpha = 0f),
                        0.7f to color.copy(alpha = 0.6f * intensity.coerceAtMost(2f)),
                        1f to color.copy(alpha = 0f),
                        start = center,
                        end = endOffset
                    ),
                    start = center,
                    end = endOffset,
                    strokeWidth = 4.dp.toPx() * intensity,
                    blendMode = BlendMode.Screen,
                    cap = StrokeCap.Round
                )
            }
        }

        // TIA CHỚP LINH KHÍ (Sparks)
        if (intensity > 1.5f) {
            for (i in 0 until 5) {
                val sparkAngle = Random.nextFloat() * 360f
                val sparkRad = Math.toRadians(sparkAngle.toDouble())
                val sparkLen = radius * (0.4f + Random.nextFloat() * 0.6f)
                val sparkEnd = Offset(
                    center.x + (sparkLen * cos(sparkRad)).toFloat(),
                    center.y + (sparkLen * sin(sparkRad)).toFloat()
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.8f),
                    start = center,
                    end = sparkEnd,
                    strokeWidth = 1.dp.toPx(),
                    blendMode = BlendMode.Screen
                )
            }
        }
        
        // Central core glow
        drawCircle(
            brush = Brush.radialGradient(
                0f to color.copy(alpha = 0.8f),
                0.5f to color.copy(alpha = 0.3f),
                1f to Color.Transparent,
                center = center,
                radius = radius * 0.4f
            ),
            radius = radius * 0.4f,
            center = center,
            blendMode = BlendMode.Screen
        )
    }
}

@Composable
fun ParticleField(modifier: Modifier = Modifier, particleCount: Int = 25, color: Color = GoldTien) {
    val infiniteTransition = rememberInfiniteTransition(label = "Particles")
    
    val particles = remember {
        List(particleCount) {
            ParticleData(
                angle = Random.nextFloat() * 360f,
                radius = 0.15f + Random.nextFloat() * 0.6f, 
                speed = 0.3f + Random.nextFloat() * 0.7f,
                size = 1f + Random.nextFloat() * 5f,
                opacity = 0.4f + Random.nextFloat() * 0.5f
            )
        }
    }

    val animationProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(12000, easing = LinearEasing),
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
            
            val sparkle = 0.6f + 0.4f * sin(animationProgress * Math.PI * 30 * particle.speed).toFloat()
            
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
    val pulseDuration = (60000 / heartRate.coerceAtLeast(40))
    
    val infiniteTransition = rememberInfiniteTransition(label = "Glow")
    val scale by infiniteTransition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(pulseDuration / 2, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )
    
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 0.6f,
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
    val infiniteTransition = rememberInfiniteTransition(label = "Breakthrough")
    
    val scale by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.9f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(400.dp)) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(GoldTien.copy(alpha = 0.5f), Color.Transparent),
                    radius = size.minDimension / 2 * scale
                )
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "CHÚC MỪNG ĐẠO HỮU",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Light,
                letterSpacing = 4.sp
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "ĐỘT PHÁ THÀNH CÔNG",
                color = GoldTien,
                fontSize = 28.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.scale(scale)
            )
            Spacer(Modifier.height(24.dp))
            Surface(
                color = GoldTien,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp)
            ) {
                Text(
                    realmName,
                    color = Color.Black,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp
                )
            }
            Spacer(Modifier.height(64.dp))
            Text(
                "Chạm để tiếp tục hành trình",
                color = Color.Gray,
                fontSize = 12.sp
            )
        }
        
        ParticleField(Modifier.fillMaxSize(), particleCount = 50)
    }
}
