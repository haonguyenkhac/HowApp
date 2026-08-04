package com.example.howapp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.howapp.data.map.CurrencyType
import com.example.howapp.data.map.DailyQuest
import com.example.howapp.data.map.DailyQuestEntity
import com.example.howapp.ui.theme.*

private fun rewardLabel(quest: DailyQuest): String {
    val currency = when (quest.rewardCurrency) {
        CurrencyType.LINH_THACH -> "${quest.rewardAmount} Linh Thạch"
        CurrencyType.YEU_DAN -> "${quest.rewardAmount} Yêu Đan"
        CurrencyType.BUA_THU_PHUC -> "${quest.rewardAmount} Bùa Thu Phục"
        null -> null
    }
    val exp = "${quest.rewardExp.toInt()} EXP"
    return if (currency == null) exp else "$currency • $exp"
}

@Composable
fun DailyQuestDialog(
    progress: DailyQuestEntity?,
    onClaim: (DailyQuest) -> Unit,
    onDismiss: () -> Unit
) {
    val claimable = DailyQuest.claimableCount(progress)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgDark,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("ĐÓNG", color = GoldTien) }
        },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Assignment, null, tint = GoldTien, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("NHẬT KHOÁ", color = GoldTien, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (claimable > 0) "$claimable nhiệm vụ đã có thể nhận thưởng"
                        else "Hoàn thành để lĩnh thưởng, sang ngày mới sẽ làm lại",
                        color = if (claimable > 0) GreenLife else Color.Gray,
                        fontSize = 10.sp
                    )
                }
            }
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (progress == null) {
                    Text("Đang khai mở Nhật Khoá...", color = Color.Gray, fontSize = 12.sp)
                } else {
                    DailyQuest.entries.forEach { quest ->
                        QuestRow(quest, progress, onClaim)
                    }
                }
            }
        }
    )
}

@Composable
private fun QuestRow(
    quest: DailyQuest,
    progress: DailyQuestEntity,
    onClaim: (DailyQuest) -> Unit
) {
    val current = quest.progressOf(progress)
    val claimed = quest.isClaimed(progress)
    val canClaim = quest.canClaim(progress)
    val ratio = (current.toFloat() / quest.target).coerceIn(0f, 1f)

    val accent = when {
        claimed -> Color.Gray
        canClaim -> GoldTien
        else -> OrthodoxColor
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = if (canClaim) 0.10f else 0.04f))
            .border(1.dp, accent.copy(alpha = if (canClaim) 0.45f else 0.15f), RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    quest.title,
                    color = if (claimed) Color.Gray else Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(quest.description, color = Color.Gray, fontSize = 10.sp)
            }

            Spacer(Modifier.width(8.dp))

            when {
                claimed -> Box(
                    Modifier.size(30.dp).background(Color.Gray.copy(0.15f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Check, null, tint = Color.Gray, modifier = Modifier.size(16.dp))
                }

                canClaim -> Button(
                    onClick = { onClaim(quest) },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldTien.copy(0.85f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text("LĨNH", color = BgDark, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                else -> Text(
                    "$current/${quest.target}",
                    color = accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
            color = accent,
            trackColor = Color.White.copy(0.06f),
            drawStopIndicator = {}
        )

        Spacer(Modifier.height(6.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.AutoAwesome, null, tint = accent, modifier = Modifier.size(11.dp))
            Spacer(Modifier.width(4.dp))
            Text(rewardLabel(quest), color = accent, fontSize = 10.sp)
        }
    }
}

/** Icon "Nhiệm Vụ" ở tab Tu Luyện, có badge số nhiệm vụ đang chờ lĩnh thưởng. */
@Composable
fun QuestMenuIcon(claimableCount: Int, onClick: () -> Unit) {
    Box {
        MenuIcon(Icons.Default.Assignment, "Nhiệm Vụ", onClick = onClick)
        if (claimableCount > 0) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-4).dp)
                    .size(16.dp)
                    .background(RedBlood, CircleShape)
                    .border(1.dp, BgDark, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("$claimableCount", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
