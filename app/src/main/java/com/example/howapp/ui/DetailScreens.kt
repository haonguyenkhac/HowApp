package com.example.howapp.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.records.SleepSessionRecord
import com.example.howapp.ui.theme.*
import com.example.howapp.utils.RealmSystem
import com.example.howapp.viewmodel.CultivationUiState
import com.example.howapp.viewmodel.StatPeriod
import java.util.Locale

@Composable
fun PeriodSelector(selected: StatPeriod, onSelected: (StatPeriod) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(0.05f))
    ) {
        StatPeriod.entries.forEach { period ->
            val isSelected = selected == period
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelected(period) }
                    .background(if (isSelected) GoldTien.copy(0.15f) else Color.Transparent)
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = when(period) {
                        StatPeriod.DAY -> "Ngày"
                        StatPeriod.WEEK -> "Tuần"
                        StatPeriod.MONTH -> "Tháng"
                        StatPeriod.YEAR -> "Năm"
                    },
                    color = if (isSelected) GoldTien else Color.Gray,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HeartRateDetailScreen(uiState: CultivationUiState, onBack: () -> Unit, onPeriodSelected: (StatPeriod) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("TÂM PHÁP (NHỊP TIM)", color = RedBlood, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = RedBlood)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BgDark)
            )
        },
        containerColor = BgDark
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp)) {
            PeriodSelector(uiState.selectedPeriod, onPeriodSelected)
            
            Card(
                modifier = Modifier.fillMaxWidth().height(280.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                        Column {
                            Text("Nhịp tim trung bình", color = Color.Gray, fontSize = 12.sp)
                            Text("${uiState.heartRate}", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Black)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("MAX: ${uiState.heartRateMax}", color = RedBlood, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("MIN: ${uiState.heartRateMin}", color = CyanEnergy, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    
            Spacer(Modifier.height(16.dp))
            if (uiState.selectedPeriod == StatPeriod.DAY) {
                HeartRateLineChart(uiState.heartRateHistory, Modifier.weight(1f).fillMaxWidth())
            } else {
                GenericStatChart(uiState.historicalHeartRate, RedBlood, uiState.isStatsLoading)
            }
        }
    }
            
            Spacer(Modifier.height(24.dp))
            Text("Lịch sử tu luyện (20 mốc gần nhất)", color = Color.Gray, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val history = uiState.heartRateHistory.reversed().take(20)
                items(history.size) { index ->
                    val bpm = history[index]
                    Row(
                        Modifier.fillMaxWidth().background(SurfaceDark, RoundedCornerShape(8.dp)).padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Favorite, null, tint = RedBlood.copy(alpha = 0.5f), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(12.dp))
                            Text("Bản ghi #${history.size - index}", color = Color.Gray, fontSize = 14.sp)
                        }
                        Text("$bpm BPM", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun HeartRateLineChart(data: List<Int>, modifier: Modifier) {
    val points = if (data.isEmpty()) listOf(70, 72, 68, 75, 71) else data.takeLast(20)
    val maxBpm = (points.maxOrNull() ?: 100).coerceAtLeast(100).toFloat()
    val minBpm = (points.minOrNull() ?: 40).coerceAtMost(40).toFloat()
    val range = (maxBpm - minBpm).coerceAtLeast(1f)

    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height
        val spacing = width / (points.size - 1).coerceAtLeast(1)

        val path = Path()
        points.forEachIndexed { index, bpm ->
            val x = index * spacing
            val y = height - ((bpm - minBpm) / range * height)
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            drawCircle(color = RedBlood, radius = 3.dp.toPx(), center = Offset(x, y))
        }

        drawPath(
            path = path,
            color = RedBlood,
            style = Stroke(width = 2.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round)
        )
        
        val fillPath = Path().apply {
            addPath(path)
            lineTo(width, height)
            lineTo(0f, height)
            close()
        }
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(listOf(RedBlood.copy(alpha = 0.2f), Color.Transparent))
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepDetailScreen(uiState: CultivationUiState, onBack: () -> Unit, onPeriodSelected: (StatPeriod) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("THIỀN ĐỊNH (GIẤC NGỦ)", color = CyanEnergy, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = CyanEnergy)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BgDark)
            )
        },
        containerColor = BgDark
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
            PeriodSelector(uiState.selectedPeriod, onPeriodSelected)

            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
            ) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(50.dp).background(CyanEnergy.copy(0.1f), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.NightsStay, null, tint = CyanEnergy)
                    }
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text("Tổng thời gian thiền định", color = Color.Gray, fontSize = 12.sp)
                        Text("${uiState.sleepMinutes / 60}h ${uiState.sleepMinutes % 60}m", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            Text(if (uiState.selectedPeriod == StatPeriod.DAY) "Biểu đồ phân tích giai đoạn" else "Xu hướng thiền định", color = Color.Gray, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))

            if (uiState.selectedPeriod == StatPeriod.DAY) {
                SleepStagesChartRedesign(uiState.sleepStages)
            } else {
                GenericStatChart(uiState.historicalSleep, Color(0xFF818CF8), uiState.isStatsLoading)
            }

            Spacer(Modifier.height(32.dp))
            if (uiState.selectedPeriod == StatPeriod.DAY) {
                Text("Thống kê chi tiết căn cơ (Gom nhóm)", color = Color.Gray, fontSize = 12.sp)
                Spacer(Modifier.height(12.dp))
                
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val aggregatedStages = uiState.sleepStages
                        .groupBy { it.stageType }
                        .map { (type, list) -> type to list.sumOf { it.durationMinutes } }
                    
                    aggregatedStages.forEach { (type, totalDuration) ->
                        Row(
                            Modifier.fillMaxWidth().background(SurfaceDark, RoundedCornerShape(12.dp)).padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(10.dp).background(getStageColor(type), CircleShape))
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(getStageName(type), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text(getStageDescription(type), color = Color.Gray, fontSize = 11.sp)
                            }
                            Text("$totalDuration phút", color = GoldTien, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SleepStagesChartRedesign(stages: List<com.example.howapp.data.SleepStageData>) {
    val validStages = stages.filter { it.durationMinutes > 0 }
    val totalMinutes = validStages.sumOf { it.durationMinutes }.coerceAtLeast(1)
    
    Column {
        Card(
            modifier = Modifier.fillMaxWidth().height(100.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            shape = RoundedCornerShape(16.dp)
        ) {
            Row(Modifier.fillMaxSize().padding(4.dp)) {
                validStages.forEach { stage ->
                    val weight = (stage.durationMinutes.toFloat() / totalMinutes).let {
                        if (it.isFinite()) it else 0f
                    }
                    if (weight > 0.01f) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(weight.coerceAtMost(1f))
                                .padding(horizontal = 1.dp)
                                .background(getStageColor(stage.stageType), RoundedCornerShape(4.dp))
                        )
                    }
                }
            }
        }
        
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            LegendItem("Sâu", getStageColor(SleepSessionRecord.STAGE_TYPE_DEEP))
            LegendItem("Nông", getStageColor(SleepSessionRecord.STAGE_TYPE_LIGHT))
            LegendItem("Mơ", getStageColor(SleepSessionRecord.STAGE_TYPE_REM))
            LegendItem("Tỉnh", getStageColor(SleepSessionRecord.STAGE_TYPE_AWAKE))
        }
    }
}

@Composable
fun LegendItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(label, color = Color.Gray, fontSize = 10.sp)
    }
}

@Composable
fun HourlyStepsChart(data: List<com.example.howapp.data.HourlyStepsData>) {
    val maxSteps = (data.maxOfOrNull { it.steps } ?: 1000).coerceAtLeast(1).toFloat()
    
    Card(
        modifier = Modifier.fillMaxWidth().height(150.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
    ) {
        Row(
            Modifier.fillMaxSize().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            (0..23).forEach { hour ->
                val steps = data.find { it.hour == hour }?.steps ?: 0
                val heightFactor = (steps / maxSteps).coerceIn(0.01f, 1f)
                
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(heightFactor)
                            .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                            .background(if (steps > 0) CyanEnergy else Color.Gray.copy(0.1f))
                    )
                    if (hour % 6 == 0) {
                        Text("${hour}h", fontSize = 8.sp, color = Color.Gray, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayDataDetailScreen(uiState: CultivationUiState, onBack: () -> Unit, onPeriodSelected: (StatPeriod) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("LINH KHÍ THIÊN ĐỊA", color = CyanEnergy, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = CyanEnergy)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BgDark)
            )
        },
        containerColor = BgDark
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
            PeriodSelector(uiState.selectedPeriod, onPeriodSelected)
            
            Card(
                modifier = Modifier.fillMaxWidth().height(220.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
                        ActivityRings(
                            stepsProgress = uiState.steps / 10000f,
                            calProgress = uiState.calories / 500f,
                            activeProgress = uiState.activeMinutes / 60f
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        LegendItem("Bước chân", CyanEnergy)
                        LegendItem("Calo", GoldTien)
                        LegendItem("Vận động", RedBlood)
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            Text(if (uiState.selectedPeriod == StatPeriod.DAY) "Biểu đồ hoạt động theo giờ" else "Xu hướng vận động", color = Color.Gray, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))

            if (uiState.selectedPeriod == StatPeriod.DAY) {
                HourlyStepsChart(uiState.hourlySteps)
            } else {
                GenericStatChart(uiState.historicalSteps, CyanEnergy, uiState.isStatsLoading)
            }

            Spacer(Modifier.height(24.dp))
            
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricDetailCard("Bước chân", "${uiState.steps}", "bước", CyanEnergy, Icons.Default.DirectionsWalk, Modifier.weight(1f))
                MetricDetailCard("Calo", "${uiState.calories.toInt()}", "kcal", GoldTien, Icons.Default.FlashOn, Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricDetailCard("Quãng đường", String.format(Locale.getDefault(), "%.2f", uiState.distance / 1000.0), "km", PurpleQi, Icons.Default.Straighten, Modifier.weight(1f))
                MetricDetailCard("Vận động", "${uiState.activeMinutes}", "phút", RedBlood, Icons.Default.Timer, Modifier.weight(1f))
            }
            
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
fun GenericStatChart(data: List<com.example.howapp.data.StatBucket>, color: Color, isLoading: Boolean = false) {
    if (isLoading) {
        Box(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = color, strokeWidth = 2.dp, modifier = Modifier.size(30.dp))
        }
        return
    }

    if (data.isEmpty()) {
        Box(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
            Text("Không có dữ liệu trong thời gian này", color = Color.Gray, fontSize = 12.sp)
        }
        return
    }
    
    val maxValue = (data.mapNotNull { it.value.takeIf { v -> v.isFinite() } }.maxOrNull() ?: 10f).coerceAtLeast(1f)
    Card(
        modifier = Modifier.fillMaxWidth().height(150.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
    ) {
        Row(
            Modifier.fillMaxSize().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            data.forEach { bucket ->
                val rawRatio = if (bucket.value.isFinite()) bucket.value / maxValue else 0f
                val heightFactor = (if (rawRatio.isFinite()) rawRatio else 0f).coerceIn(0.01f, 1f)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(heightFactor)
                            .clip(RoundedCornerShape(2.dp))
                            .background(color)
                    )
                    if (data.size <= 12 || data.indexOf(bucket) % (data.size / 5).coerceAtLeast(1) == 0) {
                        Text(bucket.label, fontSize = 7.sp, color = Color.Gray, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun ActivityRings(stepsProgress: Float, calProgress: Float, activeProgress: Float) {
    Canvas(Modifier.fillMaxSize()) {
        val strokeWidth = 12.dp.toPx()
        
        drawArc(
            color = CyanEnergy.copy(alpha = 0.1f),
            startAngle = 0f, sweepAngle = 360f, useCenter = false,
            style = Stroke(width = strokeWidth, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            topLeft = Offset(strokeWidth / 2, strokeWidth / 2),
            size = androidx.compose.ui.geometry.Size(size.width - strokeWidth, size.height - strokeWidth)
        )
        drawArc(
            color = CyanEnergy,
            startAngle = -90f, sweepAngle = 360f * stepsProgress.coerceIn(0f, 1f), useCenter = false,
            style = Stroke(width = strokeWidth, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            topLeft = Offset(strokeWidth / 2, strokeWidth / 2),
            size = androidx.compose.ui.geometry.Size(size.width - strokeWidth, size.height - strokeWidth)
        )

        val calOffset = strokeWidth * 1.5f
        drawArc(
            color = GoldTien.copy(alpha = 0.1f),
            startAngle = 0f, sweepAngle = 360f, useCenter = false,
            style = Stroke(width = strokeWidth, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            topLeft = Offset(calOffset + strokeWidth / 2, calOffset + strokeWidth / 2),
            size = androidx.compose.ui.geometry.Size(size.width - strokeWidth * 3 - strokeWidth, size.height - strokeWidth * 3 - strokeWidth)
        )
        drawArc(
            color = GoldTien,
            startAngle = -90f, sweepAngle = 360f * calProgress.coerceIn(0f, 1f), useCenter = false,
            style = Stroke(width = strokeWidth, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            topLeft = Offset(calOffset + strokeWidth / 2, calOffset + strokeWidth / 2),
            size = androidx.compose.ui.geometry.Size(size.width - strokeWidth * 3 - strokeWidth, size.height - strokeWidth * 3 - strokeWidth)
        )

        val activeOffset = strokeWidth * 3f
        drawArc(
            color = RedBlood.copy(alpha = 0.1f),
            startAngle = 0f, sweepAngle = 360f, useCenter = false,
            style = Stroke(width = strokeWidth, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            topLeft = Offset(activeOffset + strokeWidth / 2, activeOffset + strokeWidth / 2),
            size = androidx.compose.ui.geometry.Size(size.width - strokeWidth * 6 - strokeWidth, size.height - strokeWidth * 6 - strokeWidth)
        )
        drawArc(
            color = RedBlood,
            startAngle = -90f, sweepAngle = 360f * activeProgress.coerceIn(0f, 1f), useCenter = false,
            style = Stroke(width = strokeWidth, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            topLeft = Offset(activeOffset + strokeWidth / 2, activeOffset + strokeWidth / 2),
            size = androidx.compose.ui.geometry.Size(size.width - strokeWidth * 6 - strokeWidth, size.height - strokeWidth * 6 - strokeWidth)
        )
    }
}

@Composable
fun MetricDetailCard(label: String, value: String, unit: String, color: Color, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, color.copy(alpha = 0.1f))
    ) {
        Column(Modifier.padding(16.dp)) {
            Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(12.dp))
            Text(label, color = Color.Gray, fontSize = 12.sp)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(value, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(4.dp))
                Text(unit, color = color, fontSize = 10.sp, modifier = Modifier.padding(bottom = 2.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RealmDetailScreen(currentLevel: Int, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("CON ĐƯỜNG TRƯỜNG SINH", color = GoldTien, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = GoldTien)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BgDark)
            )
        },
        containerColor = BgDark
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp)) {
            Text("Các mốc cảnh giới sắp tới", color = Color.Gray, fontSize = 12.sp, modifier = Modifier.padding(bottom = 16.dp))
            
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(15) { i ->
                    val level = currentLevel + i
                    val isCurrent = i == 0
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(if (isCurrent) GoldTien.copy(alpha = 0.1f) else SurfaceDark, RoundedCornerShape(12.dp))
                            .border(1.dp, if (isCurrent) GoldTien else Color.Transparent, RoundedCornerShape(12.dp))
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(if (isCurrent) GoldTien else Color.Gray.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("$level", color = if (isCurrent) Color.Black else Color.Gray, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(
                                RealmSystem.getFullRealmName(level), 
                                color = if (isCurrent) GoldTien else Color.White, 
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
                            )
                            if (isCurrent) Text("Hiện tại", color = GoldTien, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryLogScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("NHẬT KÝ TU LUYỆN", color = GoldTien, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = GoldTien)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BgDark)
            )
        },
        containerColor = BgDark
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.History, null, modifier = Modifier.size(64.dp), tint = Color.Gray.copy(alpha = 0.3f))
                Spacer(Modifier.height(16.dp))
                Text("Chưa có nhật ký nào được ghi lại", color = Color.Gray)
                Text("Hãy tiếp tục tu luyện để lưu lại dấu ấn", color = Color.Gray, fontSize = 12.sp)
            }
        }
    }
}

fun getStageColor(type: Int): Color {
    return when (type) {
        SleepSessionRecord.STAGE_TYPE_DEEP -> Color(0xFF1E3A8A)
        SleepSessionRecord.STAGE_TYPE_LIGHT -> Color(0xFF3B82F6)
        SleepSessionRecord.STAGE_TYPE_REM -> Color(0xFF818CF8)
        SleepSessionRecord.STAGE_TYPE_AWAKE -> Color(0xFFFACC15)
        else -> Color.Gray
    }
}

fun getStageName(type: Int): String {
    return when (type) {
        SleepSessionRecord.STAGE_TYPE_DEEP -> "Ngủ Sâu (Deep)"
        SleepSessionRecord.STAGE_TYPE_LIGHT -> "Ngủ Nông (Light)"
        SleepSessionRecord.STAGE_TYPE_REM -> "Ngủ Mơ (REM)"
        SleepSessionRecord.STAGE_TYPE_AWAKE -> "Thức Dậy (Awake)"
        else -> "Không rõ"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SPO2DetailScreen(uiState: CultivationUiState, onBack: () -> Unit, onPeriodSelected: (StatPeriod) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("LINH THỨC (SPO2)", color = CyanEnergy, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = CyanEnergy)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BgDark)
            )
        },
        containerColor = BgDark
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
            PeriodSelector(uiState.selectedPeriod, onPeriodSelected)

            Card(
                modifier = Modifier.fillMaxWidth().height(250.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
            ) {
                Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Nồng độ oxy trong máu (SpO2)", color = Color.Gray, fontSize = 12.sp)
                    Text("${uiState.spo2}%", color = CyanEnergy, fontSize = 48.sp, fontWeight = FontWeight.Black)
                    
                    Spacer(Modifier.height(16.dp))
                    
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        val validData = uiState.hourlySPO2.filter { it.spo2 > 0 }
                        val max = validData.maxOfOrNull { it.spo2 } ?: 0
                        val min = validData.minOfOrNull { it.spo2 } ?: 0
                        
                        MetricSmallStat("CAO NHẤT", "$max%", CyanEnergy)
                        MetricSmallStat("THẤP NHẤT", "$min%", Color.Yellow)
                        MetricSmallStat("TRUNG BÌNH", "${uiState.spo2}%", Color.White)
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            Text("Biểu đồ linh thức", color = Color.Gray, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))

            if (uiState.selectedPeriod == StatPeriod.DAY) {
                HourlySPO2Chart(uiState.hourlySPO2)
            } else {
                GenericStatChart(uiState.historicalSPO2, CyanEnergy, uiState.isStatsLoading)
            }

            Spacer(Modifier.height(24.dp))
            Text("Lịch sử linh thức gần đây", color = Color.Gray, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val recentData = uiState.hourlySPO2.filter { it.spo2 > 0 }.reversed()
                if (recentData.isEmpty()) {
                    Text("Chưa có bản ghi nào trong 24h qua", color = Color.DarkGray, fontSize = 14.sp)
                }
                recentData.take(10).forEach { item ->
                    Row(
                        Modifier.fillMaxWidth().background(SurfaceDark, RoundedCornerShape(8.dp)).padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Giờ: ${item.hour}h:00", color = Color.Gray)
                        Text("${item.spo2}%", color = CyanEnergy, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun HourlySPO2Chart(data: List<com.example.howapp.data.HourlySPO2Data>) {
    Card(
        modifier = Modifier.fillMaxWidth().height(150.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
    ) {
        Row(
            Modifier.fillMaxSize().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            (0..23).forEach { hour ->
                val spo2 = data.find { it.hour == hour }?.spo2 ?: 0
                val heightFactor = if (spo2 > 0) (spo2 / 100f).coerceIn(0.1f, 1f) else 0.01f
                
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(heightFactor)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (spo2 > 0) CyanEnergy else Color.Gray.copy(0.1f))
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StressDetailScreen(uiState: CultivationUiState, onBack: () -> Unit, onPeriodSelected: (StatPeriod) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("TÂM MA (STRESS)", color = PurpleQi, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PurpleQi)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BgDark)
            )
        },
        containerColor = BgDark
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
            PeriodSelector(uiState.selectedPeriod, onPeriodSelected)

            Card(
                modifier = Modifier.fillMaxWidth().height(250.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
            ) {
                Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Căng thẳng (ước tính từ HR nghỉ)", color = Color.Gray, fontSize = 12.sp)
                    Text(if (uiState.stressLevel > 0) "${uiState.stressLevel}" else "--", color = PurpleQi, fontSize = 48.sp, fontWeight = FontWeight.Black)
                    
                    Spacer(Modifier.height(16.dp))
                    
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        val validData = uiState.hourlyStress.filter { it.stress > 0 }
                        val max = validData.maxOfOrNull { it.stress } ?: 0
                        val min = validData.minOfOrNull { it.stress } ?: 0
                        
                        MetricSmallStat("CAO NHẤT", "$max", RedBlood)
                        MetricSmallStat("THẤP NHẤT", "$min", GreenLife)
                        MetricSmallStat("TRUNG BÌNH", "${uiState.stressLevel}", PurpleQi)
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            Text("Biểu đồ tâm ma", color = Color.Gray, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))

            if (uiState.selectedPeriod == StatPeriod.DAY) {
                HourlyStressChart(uiState.hourlyStress)
            } else {
                GenericStatChart(uiState.historicalStress, PurpleQi, uiState.isStatsLoading)
            }

            Spacer(Modifier.height(24.dp))
            Text("Lịch sử biến động tâm ma", color = Color.Gray, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val recentData = uiState.hourlyStress.filter { it.stress > 0 }.reversed()
                if (recentData.isEmpty()) {
                    Text("Tâm cảnh bình lặng, chưa ghi nhận biến động", color = Color.DarkGray, fontSize = 14.sp)
                }
                recentData.take(10).forEach { item ->
                    Row(
                        Modifier.fillMaxWidth().background(SurfaceDark, RoundedCornerShape(8.dp)).padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Giờ: ${item.hour}h:00", color = Color.Gray)
                        Text("${item.stress}", color = PurpleQi, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun HourlyStressChart(data: List<com.example.howapp.data.HourlyStressData>) {
    Card(
        modifier = Modifier.fillMaxWidth().height(150.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
    ) {
        Row(
            Modifier.fillMaxSize().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            (0..23).forEach { hour ->
                val stress = data.find { it.hour == hour }?.stress ?: 0
                val heightFactor = if (stress > 0) (stress / 100f).coerceIn(0.1f, 1f) else 0.01f
                
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(heightFactor)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (stress > 0) PurpleQi else Color.Gray.copy(0.1f))
                )
            }
        }
    }
}

@Composable
fun MetricSmallStat(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 9.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
        Text(value, fontSize = 16.sp, color = color, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
fun TribulationScreen(uiState: com.example.howapp.viewmodel.CultivationUiState, onResolve: () -> Unit, onDismiss: () -> Unit) {
    val themeColor = when(uiState.currentPath) {
        com.example.howapp.data.CultivationPath.ORTHODOX -> OrthodoxColor
        com.example.howapp.data.CultivationPath.DEMONIC -> DemonicColor
        com.example.howapp.data.CultivationPath.CHAOS -> ChaosColor
    }
    val context = androidx.compose.ui.platform.LocalContext.current

    Box(Modifier.fillMaxSize().background(Color.Black.copy(0.9f)).clickable(enabled = false) {}, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            if (uiState.tribulationSuccess == null) {
                Text("THIÊN KIẾP GIÁNG LÂM", color = themeColor, fontSize = 24.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(16.dp))
                
                // Thanh HP (Căn Cơ)
                Text("Căn cơ hiện tại: ${String.format("%.1f", uiState.statCON)}", color = Color.Gray, fontSize = 12.sp)
                LinearProgressIndicator(
                    progress = { (uiState.statCON / 100f).coerceIn(0.1f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                    color = RedBlood,
                    trackColor = Color.White.copy(0.1f)
                )
                
                Spacer(Modifier.height(24.dp))
                Text("Tâm Ma (Stress): ${uiState.stressLevel}", color = if(uiState.stressLevel > 50) RedBlood else Color.Gray)
                
                Spacer(Modifier.height(40.dp))
                
                // Hiệu ứng sấm sét nhấp nháy
                val infiniteTransition = rememberInfiniteTransition(label = "Lightning")
                val lightningAlpha by infiniteTransition.animateFloat(
                    initialValue = 0.3f, targetValue = 1f,
                    animationSpec = infiniteRepeatable(animation = tween(100), repeatMode = RepeatMode.Reverse),
                    label = "lightning"
                )
                
                Icon(
                    Icons.Default.FlashOn, 
                    null, 
                    tint = themeColor.copy(alpha = lightningAlpha), 
                    modifier = Modifier.size(120.dp)
                )
                
                Spacer(Modifier.height(40.dp))
                
                Button(
                    onClick = { 
                        com.example.howapp.utils.HapticUtils.vibrate(context, 500)
                        onResolve() 
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = themeColor),
                    modifier = Modifier.fillMaxWidth().height(60.dp)
                ) {
                    Text("NGHỊCH THIÊN CẢI MỆNH", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            } else {
                val success = uiState.tribulationSuccess
                Icon(
                    if(success) Icons.Default.CheckCircle else Icons.Default.Error,
                    null,
                    tint = if(success) GreenLife else RedBlood,
                    modifier = Modifier.size(100.dp)
                )
                Spacer(Modifier.height(24.dp))
                Text(
                    if(success) "ĐỘ KIẾP THÀNH CÔNG!" else "ĐỘ KIẾP THẤT BẠI!",
                    color = if(success) GreenLife else RedBlood,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    if(success) "Tu vi đại tiến, căn cơ vững chắc." else "Tâm ma quấy nhiễu, căn cơ tổn hại.",
                    color = Color.Gray,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Spacer(Modifier.height(40.dp))
                TextButton(onClick = onDismiss) {
                    Text("HÀNH LỄ", color = themeColor)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QiHistoryScreen(uiState: CultivationUiState, onBack: () -> Unit, onPeriodSelected: (StatPeriod) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("LINH KHÍ CHI LỘ", color = GoldTien, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = GoldTien)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BgDark)
            )
        },
        containerColor = BgDark
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
            PeriodSelector(uiState.selectedPeriod, onPeriodSelected)

            Spacer(Modifier.height(16.dp))
            Text("Xu hướng tích lũy linh khí", color = Color.Gray, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))

            QiStackedBarChart(uiState.historicalQi, uiState.isStatsLoading)

            Spacer(Modifier.height(24.dp))
            Text("Chi tiết theo từng mốc", color = Color.Gray, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))

            uiState.historicalQi.reversed().forEach { bucket ->
                QiStatRow(bucket)
            }
        }
    }
}

@Composable
fun QiStackedBarChart(data: List<com.example.howapp.data.QiStatBucket>, isLoading: Boolean = false) {
    if (isLoading) {
        Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = GoldTien, strokeWidth = 2.dp, modifier = Modifier.size(30.dp))
        }
        return
    }

    if (data.isEmpty()) {
        Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
            Text("Thiên địa chưa sinh linh khí", color = Color.Gray, fontSize = 12.sp)
        }
        return
    }

    val maxTotal = (data.maxOfOrNull { bucket ->
        bucket.qiMap.values.filter { it.isFinite() && it > 0f }.sum()
    } ?: 10f).coerceAtLeast(1f)

    Card(
        modifier = Modifier.fillMaxWidth().height(200.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
    ) {
        Row(
            Modifier.fillMaxSize().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            data.forEach { bucket ->
                val bucketTotal = bucket.qiMap.values.filter { it.isFinite() && it > 0f }.sum()
                val effectiveMax = maxTotal.coerceAtLeast(bucketTotal).coerceAtLeast(1f)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight(0.85f), contentAlignment = Alignment.BottomCenter) {
                        Column(Modifier.fillMaxWidth()) {
                            var usedFraction = 0f
                            bucket.qiMap.forEach { (type, amount) ->
                                if (!amount.isFinite() || amount <= 0f) return@forEach
                                val color = when(type) {
                                    com.example.howapp.data.QiType.FIRE -> FireQiColor
                                    com.example.howapp.data.QiType.WATER -> WaterQiColor
                                    com.example.howapp.data.QiType.WOOD -> WoodQiColor
                                    com.example.howapp.data.QiType.METAL -> MetalQiColor
                                    else -> EarthQiColor
                                }
                                val remaining = (1f - usedFraction).coerceAtLeast(0f)
                                val heightFactor = (amount / effectiveMax).coerceIn(0f, remaining)
                                if (heightFactor > 0.01f) {
                                    usedFraction += heightFactor
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .fillMaxHeight(heightFactor)
                                            .background(color)
                                    )
                                }
                            }
                        }
                    }
                    Text(bucket.label, fontSize = 7.sp, color = Color.Gray, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

@Composable
fun QiStatRow(bucket: com.example.howapp.data.QiStatBucket) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark.copy(0.5f))
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(bucket.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                bucket.qiMap.forEach { (type, amount) ->
                    if (amount > 0) {
                        val color = when(type) {
                            com.example.howapp.data.QiType.FIRE -> FireQiColor
                            com.example.howapp.data.QiType.WATER -> WaterQiColor
                            com.example.howapp.data.QiType.WOOD -> WoodQiColor
                            com.example.howapp.data.QiType.METAL -> MetalQiColor
                            else -> EarthQiColor
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(8.dp).background(color, CircleShape))
                            Text(String.format("%.1f", amount), color = color, fontSize = 9.sp)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttributeDetailScreen(uiState: CultivationUiState, viewModel: com.example.howapp.viewmodel.CultivationViewModel, onBack: () -> Unit) {
    val themeColor = when(uiState.currentPath) {
        com.example.howapp.data.CultivationPath.ORTHODOX -> OrthodoxColor
        com.example.howapp.data.CultivationPath.DEMONIC -> DemonicColor
        com.example.howapp.data.CultivationPath.CHAOS -> ChaosColor
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("THÔNG SỐ BẢN THỂ", color = GoldTien, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = GoldTien)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BgDark)
            )
        },
        containerColor = BgDark
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            // Header: Avatar & Cảnh Giới
            item {
                Box(Modifier.fillMaxWidth().height(120.dp).background(Brush.verticalGradient(listOf(themeColor.copy(0.1f), Color.Transparent))), contentAlignment = Alignment.Center) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(80.dp).clip(CircleShape).border(2.dp, themeColor, CircleShape)) {
                            if (uiState.avatarUri.isNotEmpty()) {
                                coil.compose.AsyncImage(
                                    model = uiState.avatarUri,
                                    contentDescription = "Avatar",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                )
                            } else {
                                Icon(Icons.Default.AccountCircle, null, Modifier.fillMaxSize(), tint = Color.Gray.copy(0.3f))
                            }
                        }
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(uiState.userName, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
                            Text(RealmSystem.getFullRealmName(uiState.level), color = themeColor, fontSize = 14.sp)
                            Text("Cấp độ: ${uiState.level}", color = Color.Gray, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Thanh HP/MP/SP chi tiết
            item {
                val maxHP = (uiState.statCON * 100 + uiState.level * 200).toInt()
                val currentHP = (maxHP * (uiState.spo2 / 100f)).toInt().coerceIn(0, maxHP)
                val maxMP = (uiState.statINT * 100 + uiState.level * 50).toInt()
                val currentMP = (maxMP * (uiState.sleepMinutes / 480f)).toInt().coerceIn(0, maxMP)

                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    AttributeStatusRow("Căn Cơ (HP)", currentHP, maxHP, RedBlood, Icons.Default.Favorite)
                    AttributeStatusRow("Linh Lực (MP)", currentMP, maxMP, CyanEnergy, Icons.Default.AutoAwesome)
                    AttributeStatusRow("Thần Thức (SP)", 100 - uiState.stressLevel, 100, GreenLife, Icons.Default.Eco)
                }
            }

            item {
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Color.White.copy(0.05f))
            }

            // Nội dung thuộc tính: Nhóm Sức Mạnh
            item {
                Column(Modifier.padding(16.dp)) {
                    StatGroupHeader("SỨC MẠNH & CHIẾN ĐẤU", themeColor)
                    StatRow("Lực Đạo (STR)", uiState.statSTR, "Sát thương vật lý thô", themeColor)
                    StatRow("Cảm Quan (PER)", uiState.statPER, "Tỉ lệ đánh Chí mạng", themeColor)
                    StatRow("Thân Pháp (DEX)", uiState.statDEX, "Né tránh & Tốc độ", themeColor)
                }
            }

            // Nhóm Căn Cơ
            item {
                Column(Modifier.padding(16.dp)) {
                    StatGroupHeader("CĂN CƠ & PHÒNG NGỰ", themeColor)
                    StatRow("Căn Cơ (CON)", uiState.statCON, "Máu tối đa (HP)", themeColor)
                    StatRow("Kháng Tính (RES)", uiState.statRES, "Giảm sát thương MT", themeColor)
                    StatRow("Đạo Tâm (WIL)", uiState.statWIL, "Kháng các trạng thái tiêu cực", themeColor)
                }
            }

            // Nhóm Trí Tuệ
            item {
                Column(Modifier.padding(16.dp)) {
                    StatGroupHeader("TRÍ TUỆ & VẬN MỆNH", themeColor)
                    StatRow("Thần Thức (INT)", uiState.statINT, "Năng lượng (MP)", themeColor)
                    StatRow("Ngộ Tính (WIS)", uiState.statWIS, "Tốc độ nhận EXP", themeColor)
                    StatRow("Phúc Duyên (LUK)", uiState.statLUK, "Tỉ lệ rơi đồ hiếm", themeColor)
                    StatRow("Khí Chất (CHA)", uiState.statCHA, "Kỳ ngộ & NPC ẩn", themeColor)
                }
            }

            // Linh Khí Tích Lũy
            item {
                Column(Modifier.padding(16.dp)) {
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
                        com.example.howapp.data.QiType.FIRE to ("Hỏa" to FireQiColor),
                        com.example.howapp.data.QiType.WATER to ("Thủy" to WaterQiColor),
                        com.example.howapp.data.QiType.WOOD to ("Mộc" to WoodQiColor),
                        com.example.howapp.data.QiType.METAL to ("Kim" to MetalQiColor),
                        com.example.howapp.data.QiType.EARTH to ("Thổ" to EarthQiColor)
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
                }
            }

            item {
                Spacer(Modifier.height(16.dp))
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Color.White.copy(0.05f))
                Spacer(Modifier.height(8.dp))
                
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Âm Khí", color = Color.Cyan, fontSize = 11.sp)
                    Text(String.format(Locale.getDefault(), "%.1f", uiState.yinEnergy), color = Color.White, fontSize = 11.sp)
                    Spacer(Modifier.width(16.dp))
                    Text("Dương Khí", color = Color.Red, fontSize = 11.sp)
                    Text(String.format(Locale.getDefault(), "%.1f", uiState.yangEnergy), color = Color.White, fontSize = 11.sp)
                }
            }
            
            item { Spacer(Modifier.height(50.dp)) }
        }
    }
}

@Composable
fun AttributeStatusRow(label: String, current: Int, max: Int, color: Color, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = color, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(8.dp))
                Text(label, color = Color.Gray, fontSize = 11.sp)
            }
            Text("$current / $max", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
        val safeMax = max.coerceAtLeast(1)
        val safeProgress = (current.toFloat() / safeMax).let { if (it.isFinite()) it else 0f }.coerceIn(0f, 1f)
        LinearProgressIndicator(
            progress = { safeProgress },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            color = color,
            trackColor = Color.White.copy(0.05f)
        )
    }
}

fun getStageDescription(type: Int): String {
    return when (type) {
        SleepSessionRecord.STAGE_TYPE_DEEP -> "Tăng cường căn cơ, phục hồi thể chất."
        SleepSessionRecord.STAGE_TYPE_LIGHT -> "Thả lỏng kinh mạch, ổn định linh lực."
        SleepSessionRecord.STAGE_TYPE_REM -> "Rèn luyện thần thức, củng cố tâm trí."
        SleepSessionRecord.STAGE_TYPE_AWAKE -> "Trạng thái tỉnh táo, trở về thực tại."
        else -> "Đang trong trạng thái hư vô."
    }
}
