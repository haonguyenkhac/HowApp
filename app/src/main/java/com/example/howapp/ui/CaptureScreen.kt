package com.example.howapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.howapp.data.QiType
import com.example.howapp.ui.theme.*
import com.example.howapp.viewmodel.SpawnUiModel

fun elementLabelAndColor(type: QiType): Pair<String, Color> = when (type) {
    QiType.FIRE -> "Hỏa Khí" to FireQiColor
    QiType.WATER -> "Thủy Khí" to WaterQiColor
    QiType.WOOD -> "Mộc Khí" to WoodQiColor
    QiType.METAL -> "Kim Khí" to MetalQiColor
    QiType.EARTH -> "Thổ Khí" to EarthQiColor
    QiType.CHAOS -> "Hỗn Độn Khí" to ChaosColor
}

@Composable
fun CaptureDialog(
    spawn: SpawnUiModel,
    captureResult: Boolean?,
    distanceMeters: Float,
    buaThuPhucCount: Int,
    onAttempt: () -> Unit,
    onDismiss: () -> Unit,
    onArAttempt: (() -> Unit)? = null
) {
    val (elementLabel, elementColor) = elementLabelAndColor(spawn.monster.element)
    val withinRange = distanceMeters <= 50f
    val hasTalisman = buaThuPhucCount > 0

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(0.9f)).clickable(enabled = false) {},
        contentAlignment = Alignment.Center
    ) {
        if (captureResult == true) {
            ParticleField(color = elementColor)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            if (captureResult == null) {
                Text(spawn.monster.displayName, color = elementColor, fontSize = 22.sp, fontWeight = FontWeight.Black)
                Text(elementLabel, color = Color.Gray, fontSize = 12.sp)
                spawn.monster.loreText?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(it, color = Color.Gray, fontSize = 12.sp, textAlign = TextAlign.Center)
                }

                Spacer(Modifier.height(32.dp))
                Icon(Icons.Default.Pets, null, tint = elementColor, modifier = Modifier.height(100.dp))
                Spacer(Modifier.height(24.dp))

                Text(
                    when {
                        !hasTalisman -> "Cần Bùa Thu Phục để thi triển"
                        !withinRange -> "Còn cách ${distanceMeters.toInt()}m — hãy đến gần hơn"
                        else -> "Trong tầm thu phục"
                    },
                    color = if (withinRange && hasTalisman) GreenLife else RedBlood,
                    fontSize = 12.sp
                )
                Text("Bùa Thu Phục còn lại: $buaThuPhucCount", color = Color.Gray, fontSize = 11.sp)
                Spacer(Modifier.height(16.dp))

                Button(
                    onClick = onAttempt,
                    enabled = withinRange && hasTalisman,
                    colors = ButtonDefaults.buttonColors(containerColor = elementColor),
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                ) {
                    Text("THU PHỤC (📜 1)", color = Color.Black, fontWeight = FontWeight.Bold)
                }

                if (onArAttempt != null) {
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = onArAttempt,
                        enabled = withinRange && hasTalisman,
                        colors = ButtonDefaults.buttonColors(containerColor = GoldTien),
                        modifier = Modifier.fillMaxWidth().height(56.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("THU PHỤC TRONG AR", color = Color.Black, fontWeight = FontWeight.Bold)
                            Text("Vẽ Phong Ấn Phù — tối đa +25% tỉ lệ", color = Color.Black.copy(0.6f), fontSize = 9.sp)
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onDismiss) { Text("RỜI ĐI", color = Color.Gray) }
            } else {
                val success = captureResult
                Icon(
                    if (success) Icons.Default.CheckCircle else Icons.Default.Error,
                    null,
                    tint = if (success) GreenLife else RedBlood,
                    modifier = Modifier.height(100.dp)
                )
                Spacer(Modifier.height(24.dp))
                Text(
                    if (success) "THU PHỤC THÀNH CÔNG!" else "THU PHỤC THẤT BẠI!",
                    color = if (success) GreenLife else RedBlood,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    if (success) "${spawn.monster.displayName} đã gia nhập túi đồ của Đạo Hữu."
                    else "${spawn.monster.displayName} đã thoát khỏi vòng linh khí.",
                    color = Color.Gray,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(40.dp))
                TextButton(onClick = onDismiss) { Text("HÀNH LỄ", color = elementColor) }
            }
        }
    }
}

@Composable
fun ResourceRewardDialog(
    spawn: SpawnUiModel,
    onCollect: () -> Unit,
    onDismiss: () -> Unit,
    onArOpen: (() -> Unit)? = null
) {
    val (elementLabel, elementColor) = elementLabelAndColor(spawn.monster.element)
    val (rewardIcon, rewardLabel) = when (spawn.monster.rewardCurrency) {
        com.example.howapp.data.map.CurrencyType.LINH_THACH -> "💎" to "Linh Thạch"
        com.example.howapp.data.map.CurrencyType.YEU_DAN -> "🔮" to "Yêu Đan"
        com.example.howapp.data.map.CurrencyType.BUA_THU_PHUC -> "📜" to "Bùa Thu Phục"
        null -> "" to ""
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(0.9f)).clickable(enabled = false) {},
        contentAlignment = Alignment.Center
    ) {
        ParticleField(color = elementColor)
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            Text(spawn.monster.displayName, color = elementColor, fontSize = 22.sp, fontWeight = FontWeight.Black)
            Text(elementLabel, color = Color.Gray, fontSize = 12.sp)
            spawn.monster.loreText?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, color = Color.Gray, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(24.dp))
            Text("$rewardIcon +${spawn.monster.rewardAmount} $rewardLabel", color = GoldTien, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(32.dp))
            Button(
                onClick = onCollect,
                colors = ButtonDefaults.buttonColors(containerColor = elementColor),
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) {
                Text("NHẬN LẤY", color = Color.Black, fontWeight = FontWeight.Bold)
            }

            if (onArOpen != null) {
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onArOpen,
                    colors = ButtonDefaults.buttonColors(containerColor = GoldTien),
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("KHAI MỞ TRONG AR", color = Color.Black, fontWeight = FontWeight.Bold)
                        Text("Vẽ Khai Môn Phù để phá pháp trận", color = Color.Black.copy(0.6f), fontSize = 9.sp)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onDismiss) { Text("RỜI ĐI", color = Color.Gray) }
        }
    }
}
