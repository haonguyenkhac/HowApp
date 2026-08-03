package com.example.howapp.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.howapp.ar.ArOrientationTracker
import com.example.howapp.ar.TalismanRecognizer
import com.example.howapp.ar.toBattleSkill
import com.example.howapp.ui.theme.*
import com.example.howapp.utils.HapticUtils
import com.example.howapp.viewmodel.BattleSkill
import com.example.howapp.viewmodel.BattleUiState
import com.example.howapp.viewmodel.PlayerBattleStats
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

// Các con số dưới đây đã được nới rất nhiều so với bản đầu: bản đầu bắt người chơi vừa
// truy tìm mục tiêu ở hướng bất kỳ, vừa giữ máy trong vòng 20°, vừa quay 45° trong 1.6 giây
// để né — cộng lại là không chơi được. Nguyên tắc mới: **hình ảnh AR là phần thưởng, không
// phải bài kiểm tra**. Mọi thao tác bắt buộc đều có đường thay thế bằng một lần chạm.

/** Vòng ngắm rất rộng — chỉ cần yêu thú ở nửa khung hình phía mình là đánh được. */
private const val BATTLE_AIM_TOLERANCE_DEG = 30f

/** Quay đi bấy nhiêu độ là né được. Hạ từ 45° vì vừa nhìn màn hình vừa xoay người rất khó. */
private const val DODGE_MIN_TURN_DEG = 28f

/** Chu kỳ yêu thú ra đòn — giãn ra để có thời gian vẽ phù tử tế. */
private const val WINDUP_INTERVAL_MS = 9_000L

/** Cửa sổ né, rộng gấp đôi bản đầu. */
private const val DODGE_WINDOW_MS = 3_000L

/** Yêu thú chỉ đảo nhẹ cho có sinh khí, không còn trôi ±35° khiến người chơi mất dấu. */
private const val MONSTER_SWAY_DEG = 7f

private const val FRAME_MS = 33L

@Composable
fun ArBattleScreen(
    battle: BattleUiState,
    stats: PlayerBattleStats,
    onUseSkill: (BattleSkill) -> Unit,
    onMonsterStrike: (dodged: Boolean) -> Unit,
    onFlee: () -> Unit,
    onDismiss: () -> Unit
) {
    ArCameraPermissionGate(onDismiss = onDismiss) {
        ArBattleContent(battle, stats, onUseSkill, onMonsterStrike, onFlee, onDismiss)
    }
}

@Composable
private fun ArBattleContent(
    battle: BattleUiState,
    stats: PlayerBattleStats,
    onUseSkill: (BattleSkill) -> Unit,
    onMonsterStrike: (dodged: Boolean) -> Unit,
    onFlee: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val orientation = rememberArOrientation()
    val canvas = rememberTalismanCanvas()

    var castFeedback by remember { mutableStateOf<String?>(null) }
    var windingUp by remember { mutableStateOf(false) }
    var lastCastFailed by remember { mutableStateOf(false) }

    val finished = battle.outcome != null

    // Các vòng lặp dưới đây sống suốt trận, nên phải đọc trạng thái mới nhất thay vì bản
    // chụp lúc effect khởi động — nếu không, kiểm tra né sẽ so với hướng đã lỗi thời.
    val currentBattle by rememberUpdatedState(battle)

    // Yêu thú neo ngay trước mặt lúc vào trận, và chỉ đảo nhẹ ±7° cho có sinh khí.
    // Giữ ở state cục bộ chứ không đẩy vào ViewModel: 30 lần cập nhật mỗi giây qua MapUiState
    // sẽ kéo cả bản đồ phía sau recompose theo.
    val anchor = rememberArAnchor(orientation)
    var sway by remember { mutableStateOf(0f) }
    val monsterAzimuth = ArOrientationTracker.normalizeDegrees(anchor.azimuthDeg + sway)

    LaunchedEffect(finished) {
        if (finished) return@LaunchedEffect
        var elapsedMs = 0L
        while (true) {
            delay(FRAME_MS)
            elapsedMs += FRAME_MS
            sway = sin(elapsedMs / 5_000.0 * 2 * Math.PI).toFloat() * MONSTER_SWAY_DEG
        }
    }

    // Đã bấm nút né trong cửa sổ hiện tại chưa — đường thay thế cho việc xoay người thật.
    var dodgeTapped by remember { mutableStateOf(false) }

    // Nhịp ra đòn của yêu thú: cảnh báo trước, cho cửa sổ để né bằng cách quay người HOẶC bấm nút.
    LaunchedEffect(finished) {
        if (finished) return@LaunchedEffect
        while (true) {
            delay(WINDUP_INTERVAL_MS)
            if (currentBattle.outcome != null) break
            dodgeTapped = false
            windingUp = true
            HapticUtils.vibrate(context)
            delay(DODGE_WINDOW_MS)
            windingUp = false
            if (currentBattle.outcome != null) break

            // Né được hay không phụ thuộc hướng máy *lúc đòn tới*, đọc trực tiếp từ cảm biến.
            val delta = ArOrientationTracker.signedDelta(orientation.azimuthDeg, monsterAzimuth)
            onMonsterStrike(dodgeTapped || abs(delta) >= DODGE_MIN_TURN_DEG)
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {

        ArCameraLayer(Modifier.fillMaxSize())

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val widthPx = with(density) { maxWidth.toPx() }
            val heightPx = with(density) { maxHeight.toPx() }
            val projection = projectArEntity(
                deviceAzimuth = orientation.azimuthDeg,
                devicePitch = orientation.pitchDeg,
                anchorAzimuth = monsterAzimuth,
                anchorPitch = -6f,
                viewportWidthPx = widthPx,
                viewportHeightPx = heightPx,
                aimToleranceDeg = BATTLE_AIM_TOLERANCE_DEG
            )

            val hpRatio = (battle.monsterHp / battle.monsterMaxHp.coerceAtLeast(1f)).coerceIn(0f, 1f)

            if (projection.visible) {
                Column(
                    Modifier
                        .align(Alignment.Center)
                        .offset(
                            x = with(density) { projection.offsetXPx.toDp() },
                            y = with(density) { projection.offsetYPx.toDp() }
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ArMonsterHealthRing(hpRatio, windingUp)
                    ArEntity(
                        emoji = battle.monster.emoji,
                        displayName = battle.monster.displayName,
                        element = battle.monster.element,
                        highlighted = projection.onTarget,
                        defId = battle.monster.id,
                        // Yeu thu vao the ra don thi chuyen sang hoat anh tan cong.
                        spriteState = if (windingUp) com.example.howapp.ui.sprite.SpriteState.ATTACK
                        else com.example.howapp.ui.sprite.SpriteState.IDLE,
                        size = 150,
                        subtitle = "Yêu Khí ${battle.monsterHp.toInt()}/${battle.monsterMaxHp.toInt()}"
                    )
                }
            } else if (!finished) {
                Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ArDirectionHint(projection.azimuthDeltaDeg, projection.pitchDeltaDeg)
                    Spacer(Modifier.height(12.dp))
                    // Cửa thoát khi mất dấu: kéo yêu thú về ngay trước mặt.
                    Button(
                        onClick = { anchor.recenter(orientation.azimuthDeg) },
                        colors = ButtonDefaults.buttonColors(containerColor = CyanEnergy)
                    ) {
                        Text("ĐƯA VỀ TRƯỚC MẶT", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            if (!finished) {
                TalismanDrawLayer(
                    state = canvas,
                    enabled = projection.onTarget,
                    strokeColor = if (windingUp) RedBlood else GoldTien,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Cảnh báo né — hiện ở giữa trên, khó bỏ lỡ, kèm nút né cho ai không xoay người được.
            if (windingUp && !finished) {
                Column(
                    Modifier.align(Alignment.TopCenter).padding(top = 96.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ArDodgeWarning(
                        monsterName = battle.monster.displayName,
                        safe = dodgeTapped || abs(projection.azimuthDeltaDeg) >= DODGE_MIN_TURN_DEG,
                        tapped = dodgeTapped
                    )
                    if (!dodgeTapped) {
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                dodgeTapped = true
                                HapticUtils.vibrate(context)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CyanEnergy),
                            modifier = Modifier.height(46.dp)
                        ) {
                            Text("NÉ ĐÒN", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 15.sp)
                        }
                    }
                }
            }

            // Thanh trạng thái Đạo Hữu
            ArPlayerStatus(
                battle = battle,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 16.dp)
            )

            if (!finished) {
                ArBattleHud(
                    battle = battle,
                    onTarget = projection.onTarget,
                    strokeCount = canvas.strokes.size,
                    castFeedback = castFeedback,
                    castFailed = lastCastFailed,
                    onClear = {
                        canvas.clear()
                        castFeedback = null
                    },
                    onCast = {
                        val result = TalismanRecognizer.recognize(canvas.strokes.toList())
                        val talisman = result.talisman
                        if (talisman == null) {
                            castFeedback = "Phù văn tán loạn, chân khí không tụ được."
                            lastCastFailed = true
                        } else {
                            val skill = talisman.toBattleSkill()
                            if (battle.playerMp < skill.mpCost) {
                                castFeedback = "Không đủ chân khí cho ${skill.displayName} (cần ${skill.mpCost.toInt()})."
                                lastCastFailed = true
                            } else {
                                castFeedback = "${talisman.displayName} → ${skill.displayName}"
                                lastCastFailed = false
                                HapticUtils.vibrate(context)
                                onUseSkill(skill)
                            }
                        }
                        canvas.clear()
                    },
                    onBasicAttack = {
                        castFeedback = "Trảm Tiên Kiếm"
                        lastCastFailed = false
                        HapticUtils.vibrate(context)
                        onUseSkill(BattleSkill.TRAM_TIEN_KIEM)
                    },
                    onFlee = onFlee,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }

        if (finished) {
            ArBattleResult(battle, onDismiss)
        }
    }
}

@Composable
private fun ArMonsterHealthRing(hpRatio: Float, windingUp: Boolean) {
    val color = when {
        windingUp -> RedBlood
        hpRatio > 0.5f -> GreenLife
        hpRatio > 0.2f -> GoldTien
        else -> RedBlood
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .width(150.dp)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color.Black.copy(0.6f))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(hpRatio)
                    .fillMaxHeight()
                    .background(color)
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ArDodgeWarning(
    monsterName: String,
    safe: Boolean,
    tapped: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "DodgeWarn")
    val pulse by transition.animateFloat(
        initialValue = 0.5f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(320), RepeatMode.Reverse),
        label = "pulse"
    )

    Column(
        modifier
            .background(
                (if (safe) GreenLife else RedBlood).copy(alpha = pulse * 0.35f),
                RoundedCornerShape(16.dp)
            )
            .border(2.dp, if (safe) GreenLife else RedBlood, RoundedCornerShape(16.dp))
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            if (safe) "ĐÃ TRÁNH ĐƯỢC THẾ ĐÒN" else "$monsterName SẮP RA ĐÒN!",
            color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black
        )
        Text(
            when {
                tapped -> "Thân pháp đã dịch, đòn này không trúng"
                safe -> "Giữ nguyên hướng cho tới khi đòn đi qua"
                else -> "Bấm NÉ ĐÒN, hoặc quay người lệch hơn ${DODGE_MIN_TURN_DEG.toInt()}°"
            },
            color = Color.White.copy(0.85f), fontSize = 11.sp
        )
    }
}

@Composable
private fun ArPlayerStatus(battle: BattleUiState, modifier: Modifier = Modifier) {
    Column(
        modifier
            .background(Color.Black.copy(0.6f), RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Khí Huyết", color = Color.Gray, fontSize = 9.sp)
            Spacer(Modifier.width(6.dp))
            ArMiniBar(battle.playerHp / battle.playerMaxHp.coerceAtLeast(1f), GreenLife)
            Spacer(Modifier.width(6.dp))
            Text("${battle.playerHp.toInt()}", color = GreenLife, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Chân Khí ", color = Color.Gray, fontSize = 9.sp)
            Spacer(Modifier.width(6.dp))
            ArMiniBar(battle.playerMp / battle.playerMaxMp.coerceAtLeast(1f), CyanEnergy)
            Spacer(Modifier.width(6.dp))
            Text("${battle.playerMp.toInt()}", color = CyanEnergy, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        if (battle.pets.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                battle.pets.joinToString(" ") { it.emoji } + " trợ chiến",
                color = GoldTien, fontSize = 9.sp
            )
        }
    }
}

@Composable
private fun ArMiniBar(ratio: Float, color: Color) {
    Box(
        Modifier
            .width(90.dp)
            .height(5.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(Color.White.copy(0.15f))
    ) {
        Box(
            Modifier
                .fillMaxWidth(ratio.coerceIn(0f, 1f))
                .fillMaxHeight()
                .background(color)
        )
    }
}

@Composable
private fun ArBattleHud(
    battle: BattleUiState,
    onTarget: Boolean,
    strokeCount: Int,
    castFeedback: String?,
    castFailed: Boolean,
    onClear: () -> Unit,
    onCast: () -> Unit,
    onBasicAttack: () -> Unit,
    onFlee: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(Color.Black.copy(0.72f))
            .padding(14.dp)
    ) {
        // Bảng tra phù → chiêu, luôn hiện vì đây là toàn bộ bộ điều khiển của trận đánh.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            TalismanRecognizer.Talisman.entries.forEach { talisman ->
                val skill = talisman.toBattleSkill()
                val affordable = battle.playerMp >= skill.mpCost
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        talisman.glyph,
                        color = if (affordable) GoldTien else Color.DarkGray,
                        fontSize = 20.sp
                    )
                    Text(
                        skill.displayName,
                        color = if (affordable) Color.White else Color.DarkGray,
                        fontSize = 7.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (skill.mpCost > 0f) "${skill.mpCost.toInt()} khí" else "miễn phí",
                        color = Color.Gray, fontSize = 7.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Text(
            castFeedback ?: when {
                !onTarget -> "Quay máy về phía yêu thú là đánh được."
                strokeCount == 0 -> "Bấm CHÉM để đánh thường, hoặc vẽ phù chú để ra chiêu mạnh."
                else -> "Đã vẽ $strokeCount nét — thi triển hoặc vẽ lại."
            },
            color = when {
                castFeedback != null && castFailed -> RedBlood
                castFeedback != null -> GoldTien
                onTarget -> Color.White
                else -> Color.Gray
            },
            fontSize = 11.sp
        )

        Spacer(Modifier.height(6.dp))

        // Ba dòng log cuối, đủ để biết vừa xảy ra gì mà không che mất camera.
        Box(Modifier.fillMaxWidth().height(44.dp)) {
            LazyColumn {
                items(battle.log.takeLast(3)) { line ->
                    Text(line, color = Color.Gray, fontSize = 9.sp)
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onFlee) {
                Icon(Icons.Default.DirectionsRun, null, tint = Color.Gray, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("TRIỆT LUI", color = Color.Gray, fontSize = 11.sp)
            }
            Spacer(Modifier.weight(1f))
            if (strokeCount > 0) {
                TextButton(onClick = onClear) {
                    Icon(Icons.Default.Refresh, null, tint = Color.Gray, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("VẼ LẠI", color = Color.Gray, fontSize = 11.sp)
                }
                Spacer(Modifier.width(6.dp))
            }

            // Đòn thường bằng một lần chạm: vẽ phù chỉ để ra chiêu mạnh, không phải nghĩa vụ.
            Button(
                onClick = onBasicAttack,
                enabled = onTarget,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyanEnergy,
                    disabledContainerColor = Color.DarkGray
                )
            ) {
                Text("CHÉM", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 12.sp)
            }
            Spacer(Modifier.width(6.dp))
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

@Composable
private fun ArBattleResult(battle: BattleUiState, onDismiss: () -> Unit) {
    val victory = battle.outcome == com.example.howapp.viewmodel.BattleOutcome.VICTORY
    val color = if (victory) GreenLife else RedBlood

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(0.9f)),
        contentAlignment = Alignment.Center
    ) {
        Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(96.dp).background(color.copy(0.15f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(battle.monster.emoji, fontSize = 44.sp)
            }
            Spacer(Modifier.height(20.dp))
            Text(
                when (battle.outcome) {
                    com.example.howapp.viewmodel.BattleOutcome.VICTORY -> "TRẢM YÊU THÀNH CÔNG!"
                    com.example.howapp.viewmodel.BattleOutcome.DEFEAT -> "GIAO ĐẤU THẤT BẠI!"
                    else -> "ĐÃ TRIỆT LUI"
                },
                color = color, fontSize = 21.sp, fontWeight = FontWeight.Black
            )
            if (victory) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "+${battle.rewardExp.toInt()} EXP · 💎 +${battle.rewardLinhThach} Linh Thạch",
                    color = GoldTien, fontSize = 13.sp
                )
                if (battle.rewardYeuDan) Text("🔮 +1 Yêu Đan", color = GoldTien, fontSize = 13.sp)
            }
            Spacer(Modifier.height(36.dp))
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = color),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Icon(Icons.Default.Close, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("HÀNH LỄ", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}
