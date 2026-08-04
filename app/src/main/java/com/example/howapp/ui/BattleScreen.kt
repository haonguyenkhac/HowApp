package com.example.howapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.howapp.ui.theme.*
import com.example.howapp.utils.ElementSystem
import com.example.howapp.viewmodel.BattleOutcome
import com.example.howapp.viewmodel.BattleSkill
import com.example.howapp.viewmodel.BattleUiState
import com.example.howapp.viewmodel.PlayerBattleStats

@Composable
fun BattleScreen(
    battle: BattleUiState,
    stats: PlayerBattleStats,
    onUseSkill: (BattleSkill) -> Unit,
    onFlee: () -> Unit,
    onDismiss: () -> Unit
) {
    val (elementLabel, elementColor) = elementLabelAndColor(battle.monster.element)

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(0.94f)).clickable(enabled = false) {},
        contentAlignment = Alignment.Center
    ) {
        if (battle.outcome != null) {
            BattleResultView(battle, elementColor, onDismiss)
            return@Box
        }

        Column(Modifier.fillMaxWidth().padding(24.dp).verticalScroll(rememberScrollState())) {
            Text(battle.monster.displayName, color = elementColor, fontSize = 20.sp, fontWeight = FontWeight.Black)
            Text(elementLabel, color = Color.Gray, fontSize = 11.sp)
            Spacer(Modifier.height(8.dp))
            StatBar("Yêu Khí", battle.monsterHp, battle.monsterMaxHp, RedBlood)

            Spacer(Modifier.height(24.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Đạo Hữu", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                val (playerElementLabel, playerElementColor) = elementLabelAndColor(battle.playerElement)
                Text(playerElementLabel, color = playerElementColor, fontSize = 10.sp)
                Spacer(Modifier.width(8.dp))
                elementRelationBadge(battle.playerElement, battle.monster.element)?.let { (text, color) ->
                    Text(text, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            StatBar("Khí Huyết", battle.playerHp, battle.playerMaxHp, GreenLife)
            StatBar("Chân Khí", battle.playerMp, battle.playerMaxMp, CyanEnergy)

            if (battle.pets.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Trợ chiến:", color = Color.Gray, fontSize = 10.sp)
                    battle.pets.forEach { pet ->
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "${pet.emoji} ${pet.displayName}",
                            color = elementLabelAndColor(pet.element).second,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            Spacer(Modifier.height(16.dp))
            Column(
                Modifier.fillMaxWidth().height(90.dp).background(Color.White.copy(0.05f), RoundedCornerShape(8.dp)).padding(8.dp)
            ) {
                LazyColumn {
                    items(battle.log.takeLast(20)) { line ->
                        Text(line, color = Color.Gray, fontSize = 10.sp)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth()) {
                SkillButton(BattleSkill.TRAM_TIEN_KIEM, battle.playerMp, elementColor, Modifier.weight(1f)) { onUseSkill(it) }
                Spacer(Modifier.width(8.dp))
                SkillButton(BattleSkill.CUU_THIEN_LOI_DINH, battle.playerMp, elementColor, Modifier.weight(1f)) { onUseSkill(it) }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                SkillButton(BattleSkill.HO_THE_TU_KHI, battle.playerMp, elementColor, Modifier.weight(1f)) { onUseSkill(it) }
                Spacer(Modifier.width(8.dp))
                SkillButton(BattleSkill.TRAM_SAT_THAN_THONG, battle.playerMp, elementColor, Modifier.weight(1f)) { onUseSkill(it) }
            }

            Spacer(Modifier.height(16.dp))
            TextButton(onClick = onFlee, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.DirectionsRun, null, tint = Color.Gray, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("BỎ CHẠY", color = Color.Gray)
            }
        }
    }
}

/** Nhãn ngắn cho quan hệ ngũ hành giữa người chơi và yêu thú; null khi trung tính. */
private fun elementRelationBadge(
    playerElement: com.example.howapp.data.QiType,
    monsterElement: com.example.howapp.data.QiType
): Pair<String, Color>? = when (ElementSystem.relationOf(playerElement, monsterElement)) {
    ElementSystem.Relation.KHAC -> "⚔ TƯƠNG KHẮC ×1.35" to GreenLife
    ElementSystem.Relation.BI_KHAC -> "⚠ BỊ ÁP CHẾ ×0.75" to RedBlood
    ElementSystem.Relation.SINH -> "◇ TƯƠNG SINH ×0.90" to Color.Gray
    ElementSystem.Relation.HON_DON -> "✦ HỖN ĐỘN ×1.15" to GoldTien
    ElementSystem.Relation.TRUNG_TINH -> null
}

@Composable
private fun StatBar(label: String, current: Float, max: Float, color: Color) {
    Text("$label: ${current.toInt()}/${max.toInt()}", color = Color.Gray, fontSize = 10.sp)
    LinearProgressIndicator(
        progress = { (current / max.coerceAtLeast(1f)).coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
        color = color,
        trackColor = Color.White.copy(0.1f)
    )
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun SkillButton(skill: BattleSkill, currentMp: Float, themeColor: Color, modifier: Modifier, onClick: (BattleSkill) -> Unit) {
    val enabled = currentMp >= skill.mpCost
    Button(
        onClick = { onClick(skill) },
        enabled = enabled,
        modifier = modifier.height(56.dp),
        colors = ButtonDefaults.buttonColors(containerColor = themeColor, disabledContainerColor = Color.DarkGray),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(skill.displayName, color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1)
            Text(if (skill.mpCost > 0) "${skill.mpCost.toInt()} Khí" else "Miễn phí", color = Color.Black.copy(0.6f), fontSize = 8.sp)
        }
    }
}

@Composable
private fun BattleResultView(battle: BattleUiState, elementColor: Color, onDismiss: () -> Unit) {
    val victory = battle.outcome == BattleOutcome.VICTORY
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
        Icon(
            if (victory) Icons.Default.CheckCircle else Icons.Default.Error,
            null,
            tint = if (victory) GreenLife else RedBlood,
            modifier = Modifier.height(100.dp)
        )
        Spacer(Modifier.height(24.dp))
        Text(
            when (battle.outcome) {
                BattleOutcome.VICTORY -> "TRẢM YÊU THÀNH CÔNG!"
                BattleOutcome.DEFEAT -> "GIAO ĐẤU THẤT BẠI!"
                else -> "ĐÃ TRIỆT LUI"
            },
            color = if (victory) GreenLife else RedBlood,
            fontSize = 22.sp,
            fontWeight = FontWeight.Black
        )
        if (victory) {
            Spacer(Modifier.height(12.dp))
            Text("+${battle.rewardExp.toInt()} EXP · 💎 +${battle.rewardLinhThach} Linh Thạch", color = GoldTien, fontSize = 13.sp)
            if (battle.rewardYeuDan) Text("🔮 +1 Yêu Đan", color = GoldTien, fontSize = 13.sp)
        }
        Spacer(Modifier.height(40.dp))
        TextButton(onClick = onDismiss) { Text("HÀNH LỄ", color = elementColor) }
    }
}
