package com.example.howapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.howapp.ui.theme.*
import com.example.howapp.viewmodel.CultivationUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(uiState: CultivationUiState, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("KÍNH CHIẾU YÊU (DIAGNOSTICS)", color = GoldTien, fontSize = 16.sp) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = GoldTien)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BgDark)
            )
        },
        containerColor = BgDark
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Text(
                "Dữ liệu RAW nhận được từ Health Connect",
                color = Color.Gray,
                fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            if (uiState.rawHealthData == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = GoldTien)
                        Spacer(Modifier.height(16.dp))
                        Text("Đang lấy dữ liệu từ Health Connect...", color = Color.Gray)
                        Text("(Nếu quá lâu, hãy kiểm tra quyền truy cập)", color = Color.Gray, fontSize = 10.sp)
                    }
                }
            } else {
                val data = uiState.rawHealthData
                val items = listOf(
                    "Số bước (Steps)" to "${data.steps}",
                    "Nhịp tim (Heart Rate)" to "${data.heartRate} BPM",
                    "Calo (Calories)" to "${data.calories} kcal",
                    "Quãng đường (Distance)" to "${data.distance} meters",
                    "SpO2" to "${data.spo2}%",
                    "Thời gian ngủ (Sleep)" to "${data.sleepDurationMinutes} minutes (${data.sleepDurationMinutes / 60}h ${data.sleepDurationMinutes % 60}m)",
                    "Phút hoạt động (Active)" to "${data.activeMinutes} minutes",
                    "Số buổi tập (Exercise)" to "${data.exerciseSessions}",
                    "Tốc độ tối đa (Max Speed)" to "${data.maxSpeed} m/s"
                )

                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(items) { (label, value) ->
                        DiagnosticItem(label, value)
                    }
                }
                
                Spacer(Modifier.height(24.dp))
                
                Text(
                    "Lưu ý: Nếu số liệu này khác với Mi Fitness, nghĩa là Mi Fitness chưa đẩy đủ dữ liệu sang Google Health Connect.",
                    color = RedBlood.copy(alpha = 0.7f),
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

@Composable
fun DiagnosticItem(label: String, value: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = Color.Gray, fontSize = 14.sp)
            Text(value, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}
