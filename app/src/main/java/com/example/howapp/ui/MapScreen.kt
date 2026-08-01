package com.example.howapp.ui

import android.content.Context
import android.location.Location
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.howapp.data.map.EncounterType
import com.example.howapp.ui.theme.BgDark
import com.example.howapp.ui.theme.CyanEnergy
import com.example.howapp.ui.theme.GoldTien
import com.example.howapp.viewmodel.MapViewModel
import com.example.howapp.viewmodel.PlayerBattleStats
import com.example.howapp.viewmodel.SpawnUiModel
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import kotlinx.coroutines.delay

private const val RADAR_RANGE_METERS = 300.0

private fun distanceMetersTo(from: GeoPoint?, spawn: SpawnUiModel): Float {
    if (from == null) return Float.MAX_VALUE
    val results = FloatArray(1)
    Location.distanceBetween(from.latitude, from.longitude, spawn.lat, spawn.lng, results)
    return results[0]
}

@Composable
fun MapScreen(mapViewModel: MapViewModel, stats: PlayerBattleStats) {
    val mapUiState by mapViewModel.uiState.collectAsState()
    var searchQuery by remember { mutableStateOf("") }
    var showCheckDialog by remember { mutableStateOf(false) }

    // Chỉ những thực thể trong bán kính radar quanh Đạo Hữu mới được hiển thị/tương tác.
    val spawnsInRadar = remember(mapUiState.nearbySpawns, mapUiState.currentLocation) {
        val loc = mapUiState.currentLocation
        if (loc == null) emptyList() else mapUiState.nearbySpawns.filter { distanceMetersTo(loc, it) <= RADAR_RANGE_METERS }
    }

    val pulseOverlay = remember { RadarPulseOverlay(RADAR_RANGE_METERS) }
    var mapViewRef by remember { mutableStateOf<MapView?>(null) }

    // Animation radar tỏa ra liên tục từ vị trí của Đạo Hữu ngay trên bản đồ.
    LaunchedEffect(Unit) {
        while (true) {
            pulseOverlay.phase = (pulseOverlay.phase + 0.012f) % 1f
            mapViewRef?.invalidate()
            delay(16)
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                    controller.setZoom(17.0)
                    overlays.add(pulseOverlay)
                    mapViewRef = this
                }
            },
            update = { mapView ->
                mapView.overlays.clear()
                mapView.overlays.add(pulseOverlay)
                pulseOverlay.center = mapUiState.currentLocation

                val cameraTarget = mapUiState.mapCameraTarget ?: mapUiState.currentLocation
                cameraTarget?.let { mapView.controller.setCenter(it) }

                mapUiState.currentLocation?.let { loc ->
                    mapView.overlays.add(
                        Marker(mapView).apply {
                            position = loc
                            title = "Vị trí của Đạo Hữu"
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            icon = emojiMarkerIcon(mapView.context, "🧘", CyanEnergy.toArgb())
                        }
                    )
                }

                spawnsInRadar.forEach { spawn ->
                    mapView.overlays.add(
                        Marker(mapView).apply {
                            position = GeoPoint(spawn.lat, spawn.lng)
                            title = spawn.monster.displayName
                            snippet = "${spawn.monster.type} · ${spawn.monster.rarity}"
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            icon = emojiMarkerIcon(mapView.context, spawn.monster.emoji, rarityColorArgb(spawn.monster.rarity))
                            setOnMarkerClickListener { _, _ ->
                                mapViewModel.onEntityTapped(spawn.spawnId, stats)
                                true
                            }
                        }
                    )
                }

                mapView.invalidate()
            },
            onRelease = {
                mapViewRef = null
                it.onDetach()
            }
        )

        // --- Nhãn tên Linh Địa ---
        mapUiState.currentRegionName?.let { name ->
            Box(
                Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
                    .background(Color.Black.copy(0.5f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text("Đang ở: $name", color = GoldTien, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // --- Thanh công cụ tìm kiếm / kiểm tra / về vị trí ---
        Row(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = 60.dp, start = 12.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.weight(1f).height(48.dp),
                placeholder = { Text("Tìm địa danh...", fontSize = 12.sp) },
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp, color = Color.White),
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Black.copy(0.5f),
                    unfocusedContainerColor = Color.Black.copy(0.5f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                trailingIcon = {
                    IconButton(onClick = { mapViewModel.searchPlace(searchQuery) }) {
                        Icon(Icons.Default.Search, "Tìm kiếm", tint = GoldTien)
                    }
                }
            )
            Spacer(Modifier.width(8.dp))
            MapToolButton(Icons.Default.Info) { showCheckDialog = true }
            Spacer(Modifier.width(8.dp))
            MapToolButton(Icons.Default.MyLocation) { mapViewModel.recenterToMe() }
        }

        // --- Cụm Thần Hành / D-Pad ---
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (mapUiState.simulationMode) {
                DPad(onMove = mapViewModel::moveSimulated)
                Spacer(Modifier.height(8.dp))
            }
            MapToolButton(
                icon = Icons.Default.Explore,
                tint = if (mapUiState.simulationMode) GoldTien else Color.Gray,
                onClick = { mapViewModel.toggleSimulationMode(!mapUiState.simulationMode) }
            )
            Text(
                if (mapUiState.simulationMode) "Thần Hành: BẬT" else "Thần Hành: TẮT",
                color = if (mapUiState.simulationMode) GoldTien else Color.Gray,
                fontSize = 9.sp
            )
        }

        // --- Dialogs / overlay theo trạng thái ---
        if (showCheckDialog) {
            val loc = mapUiState.currentLocation
            AlertDialog(
                onDismissRequest = { showCheckDialog = false },
                confirmButton = { TextButton(onClick = { showCheckDialog = false }) { Text("ĐÓNG", color = GoldTien) } },
                title = { Text(mapUiState.currentRegionName ?: "Chưa xác định vị trí") },
                text = {
                    Column {
                        Text("Tọa độ: ${loc?.latitude?.let { "%.4f".format(it) } ?: "--"}, ${loc?.longitude?.let { "%.4f".format(it) } ?: "--"}")
                        Spacer(Modifier.height(8.dp))
                        Text("Yêu Thú: ${spawnsInRadar.count { it.monster.type == EncounterType.YEU_THU }}")
                        Text("Linh Thú: ${spawnsInRadar.count { it.monster.type == EncounterType.LINH_THU }}")
                        Text("Kỳ Ngộ/Bí Cảnh: ${spawnsInRadar.count { it.monster.type == EncounterType.KY_NGO || it.monster.type == EncounterType.BI_CANH }}")
                    }
                }
            )
        }

        mapUiState.searchError?.let { error ->
            AlertDialog(
                onDismissRequest = { mapViewModel.dismissSearchError() },
                confirmButton = { TextButton(onClick = { mapViewModel.dismissSearchError() }) { Text("ĐÓNG", color = GoldTien) } },
                text = { Text(error) }
            )
        }

        if (mapUiState.showCaptureDialog) {
            val spawn = mapUiState.nearbySpawns.firstOrNull { it.spawnId == mapUiState.selectedSpawnId }
            if (spawn != null) {
                CaptureDialog(
                    spawn = spawn,
                    captureResult = mapUiState.captureResult,
                    distanceMeters = distanceMetersTo(mapUiState.currentLocation, spawn),
                    buaThuPhucCount = mapUiState.currency?.buaThuPhuc ?: 0,
                    onAttempt = { mapViewModel.resolveCapture(spawn.spawnId, stats.per, stats.luk) },
                    onDismiss = { mapViewModel.dismissCaptureDialog() }
                )
            }
        }

        mapUiState.resourceRewardSpawnId?.let { spawnId ->
            val spawn = mapUiState.nearbySpawns.firstOrNull { it.spawnId == spawnId }
            if (spawn != null) {
                ResourceRewardDialog(
                    spawn = spawn,
                    onCollect = { mapViewModel.collectResourceReward(spawnId) },
                    onDismiss = { mapViewModel.dismissResourceReward() }
                )
            }
        }

        mapUiState.battleState?.let { battle ->
            BattleScreen(
                battle = battle,
                stats = stats,
                onUseSkill = { mapViewModel.useSkill(it, stats) },
                onFlee = { mapViewModel.fleeBattle() },
                onDismiss = { mapViewModel.dismissBattleResult() }
            )
        }
    }
}

@Composable
private fun MapToolButton(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color = GoldTien, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(Color.Black.copy(0.5f)),
        contentAlignment = Alignment.Center
    ) {
        IconButton(onClick = onClick) {
            Icon(icon, null, tint = tint)
        }
    }
}

@Composable
private fun DPad(onMove: (Int, Int) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        MapToolButton(Icons.Default.KeyboardArrowUp) { onMove(1, 0) }
        Row {
            MapToolButton(Icons.Default.KeyboardArrowLeft) { onMove(0, -1) }
            Spacer(Modifier.width(48.dp))
            MapToolButton(Icons.Default.KeyboardArrowRight) { onMove(0, 1) }
        }
        MapToolButton(Icons.Default.KeyboardArrowDown) { onMove(-1, 0) }
    }
}
