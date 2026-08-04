package com.example.howapp.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.howapp.ar.ArKind
import com.example.howapp.ar.ArOutcome
import com.example.howapp.ar.ArSession
import com.example.howapp.ar.TalismanRecognizer
import com.example.howapp.ui.sprite.MonsterVisual
import com.example.howapp.ui.theme.*
import kotlin.math.abs

/**
 * Thực thể phải nằm trong vòng này mới cho vẽ phù chú. Nới từ 14° lên 30° — bản đầu quá
 * chặt, vừa phải giữ máy yên vừa vẽ vòng tròn bằng ngón tay là gần như không làm nổi.
 */
private const val AIM_TOLERANCE_DEG = 30f

@Composable
fun ArEncounterScreen(
    session: ArSession,
    onOutcome: (ArOutcome) -> Unit,
    onDismiss: () -> Unit
) {
    ArCameraPermissionGate(onDismiss = onDismiss) {
        ArEncounterContent(session, onOutcome, onDismiss)
    }
}

@Composable
private fun ArEncounterContent(
    session: ArSession,
    onOutcome: (ArOutcome) -> Unit,
    onDismiss: () -> Unit
) {
    val density = LocalDensity.current
    val orientation = rememberArOrientation()
    val canvas = rememberTalismanCanvas()
    // Neo ngay trước mặt lúc mở camera, không bắt Đạo Hữu đi tìm ở hướng bất kỳ.
    val anchor = rememberArAnchor(orientation)
    var outcome by remember { mutableStateOf<ArOutcome?>(null) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {

        ArCameraLayer(Modifier.fillMaxSize())

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val widthPx = with(density) { maxWidth.toPx() }
            val heightPx = with(density) { maxHeight.toPx() }
            val projection = projectArEntity(
                deviceAzimuth = orientation.azimuthDeg,
                devicePitch = orientation.pitchDeg,
                anchorAzimuth = anchor.azimuthDeg,
                anchorPitch = session.anchorPitchDeg,
                viewportWidthPx = widthPx,
                viewportHeightPx = heightPx,
                aimToleranceDeg = AIM_TOLERANCE_DEG
            )

            if (projection.visible) {
                ArEntity(
                    emoji = session.monster.emoji,
                    displayName = session.monster.displayName,
                    element = session.monster.element,
                    highlighted = projection.onTarget,
                    defId = session.monster.id,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset(
                            x = with(density) { projection.offsetXPx.toDp() },
                            y = with(density) { projection.offsetYPx.toDp() }
                        )
                )
            } else {
                Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ArDirectionHint(projection.azimuthDeltaDeg, projection.pitchDeltaDeg)
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { anchor.recenter(orientation.azimuthDeg) },
                        colors = ButtonDefaults.buttonColors(containerColor = CyanEnergy)
                    ) {
                        Text("ĐƯA VỀ TRƯỚC MẶT", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            if (session.requiredTalisman != null && outcome == null) {
                TalismanDrawLayer(
                    state = canvas,
                    enabled = projection.onTarget,
                    modifier = Modifier.fillMaxSize()
                )
            }

            ArEncounterHud(
                session = session,
                onTarget = projection.onTarget,
                strokeCount = canvas.strokes.size,
                onDismiss = onDismiss,
                onClear = { canvas.clear() },
                onCast = {
                    val result = TalismanRecognizer.recognize(canvas.strokes.toList())
                    val required = session.requiredTalisman
                    val matched = result.talisman != null && result.talisman == required
                    outcome = ArOutcome(
                        success = matched,
                        talisman = result.talisman,
                        accuracy = result.accuracy,
                        message = when {
                            matched -> "${result.talisman?.displayName} thành hình! Linh khí bùng lên."
                            result.talisman != null ->
                                "Nét vẽ thành ${result.talisman.displayName}, không phải ${required?.displayName}."
                            else -> "Phù văn tán loạn, linh khí không tụ được."
                        }
                    )
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        outcome?.let { result ->
            ArOutcomeOverlay(
                session = session,
                outcome = result,
                onConfirm = { onOutcome(result) },
                onRetry = {
                    canvas.clear()
                    outcome = null
                }
            )
        }
    }
}

@Composable
internal fun ArEntity(
    emoji: String,
    displayName: String,
    element: com.example.howapp.data.QiType,
    highlighted: Boolean,
    size: Int = 170,
    subtitle: String? = null,
    /** Có sprite thì vẽ sprite; để trống thì luôn dùng emoji. */
    defId: String = "",
    spriteState: com.example.howapp.ui.sprite.SpriteState = com.example.howapp.ui.sprite.SpriteState.IDLE,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "ArEntity")
    val float by transition.animateFloat(
        initialValue = -6f, targetValue = 6f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "float"
    )
    val glow by transition.animateFloat(
        initialValue = 0.25f, targetValue = 0.6f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Reverse),
        label = "glow"
    )

    val (elementLabel, elementColor) = elementLabelAndColor(element)
    val ringColor = if (highlighted) GoldTien else elementColor

    Column(
        modifier = modifier.offset(y = float.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(size.dp)
                .background(ringColor.copy(alpha = glow * 0.35f), CircleShape)
                .border(2.dp, ringColor.copy(alpha = glow + 0.3f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            MonsterVisual(
                defId = defId,
                emojiFallback = emoji,
                sizeDp = (size * 0.72f).toInt(),
                state = spriteState
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(displayName, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
        Text(subtitle ?: elementLabel, color = elementColor, fontSize = 11.sp)
    }
}

@Composable
internal fun ArDirectionHint(
    azimuthDelta: Float,
    pitchDelta: Float,
    modifier: Modifier = Modifier
) {
    val horizontal = if (azimuthDelta > 0f) "→ Quay sang PHẢI" else "← Quay sang TRÁI"
    val vertical = when {
        pitchDelta > AR_VERTICAL_FOV_DEG / 2f -> "↓ Chúi máy xuống"
        pitchDelta < -AR_VERTICAL_FOV_DEG / 2f -> "↑ Ngẩng máy lên"
        else -> null
    }

    Column(
        modifier = modifier
            .background(Color.Black.copy(0.55f), RoundedCornerShape(16.dp))
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Linh khí dao động phía khác", color = Color.Gray, fontSize = 11.sp)
        Spacer(Modifier.height(6.dp))
        Text(horizontal, color = GoldTien, fontSize = 16.sp, fontWeight = FontWeight.Black)
        vertical?.let {
            Spacer(Modifier.height(4.dp))
            Text(it, color = CyanEnergy, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
        Text("Lệch ${abs(azimuthDelta).toInt()}°", color = Color.Gray, fontSize = 10.sp)
    }
}

@Composable
private fun ArEncounterHud(
    session: ArSession,
    onTarget: Boolean,
    strokeCount: Int,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
    onCast: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(Color.Black.copy(0.7f))
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(session.title, color = GoldTien, fontSize = 14.sp, fontWeight = FontWeight.Black)
                Text(
                    when {
                        session.requiredTalisman == null -> "Quay máy để ngắm linh thú của Đạo Hữu."
                        !onTarget -> "Đưa mục tiêu vào giữa tầm ngắm trước khi vẽ phù."
                        strokeCount == 0 -> session.requiredTalisman.hint
                        else -> "Đã vẽ $strokeCount nét. Thi triển hoặc vẽ lại."
                    },
                    color = if (onTarget || session.requiredTalisman == null) Color.White else Color.Gray,
                    fontSize = 11.sp
                )
            }
            session.requiredTalisman?.let { talisman ->
                Spacer(Modifier.width(12.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(talisman.glyph, color = GoldTien, fontSize = 26.sp)
                    Text(talisman.displayName, color = Color.Gray, fontSize = 8.sp)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, null, tint = Color.Gray, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("RỜI ĐI", color = Color.Gray, fontSize = 12.sp)
            }
            Spacer(Modifier.weight(1f))

            if (session.requiredTalisman != null) {
                if (strokeCount > 0) {
                    TextButton(onClick = onClear) {
                        Icon(Icons.Default.Refresh, null, tint = Color.Gray, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("VẼ LẠI", color = Color.Gray, fontSize = 12.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                }
                Button(
                    onClick = onCast,
                    enabled = strokeCount > 0,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GoldTien,
                        disabledContainerColor = Color.DarkGray
                    )
                ) {
                    Text("THI TRIỂN", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun ArOutcomeOverlay(
    session: ArSession,
    outcome: ArOutcome,
    onConfirm: () -> Unit,
    onRetry: () -> Unit
) {
    val color = if (outcome.success) GreenLife else RedBlood
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(0.88f)),
        contentAlignment = Alignment.Center
    ) {
        Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                if (outcome.success) Icons.Default.Check else Icons.Default.Close,
                null, tint = color, modifier = Modifier.size(72.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text(
                if (outcome.success) "PHÙ CHÚ THÀNH HÌNH" else "PHÙ CHÚ THẤT BẠI",
                color = color, fontSize = 20.sp, fontWeight = FontWeight.Black
            )
            Spacer(Modifier.height(8.dp))
            Text(outcome.message, color = Color.Gray, fontSize = 13.sp, textAlign = TextAlign.Center)

            if (outcome.success) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Độ chuẩn nét vẽ: ${(outcome.accuracy * 100).toInt()}%",
                    color = GoldTien, fontSize = 12.sp, fontWeight = FontWeight.Bold
                )
                Text(
                    when (session.kind) {
                        ArKind.THU_PHUC -> "Nét vẽ càng chuẩn, tỉ lệ thu phục càng cao."
                        ArKind.KHAI_BI_CANH -> "Bí cảnh đã mở, tiến vào nhận cơ duyên."
                        ArKind.TRIEU_HOI -> ""
                    },
                    color = Color.Gray, fontSize = 10.sp, textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(32.dp))
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = color),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text(
                    if (outcome.success) "TIẾP NHẬN" else "ĐÀNH VẬY",
                    color = Color.Black, fontWeight = FontWeight.Bold
                )
            }
            if (!outcome.success) {
                TextButton(onClick = onRetry) { Text("VẼ LẠI PHÙ CHÚ", color = GoldTien) }
            }
        }
    }
}
