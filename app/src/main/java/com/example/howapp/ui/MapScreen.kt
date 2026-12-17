package com.example.howapp.ui

import android.content.Context
import android.location.Location
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.howapp.R
import com.example.howapp.data.map.EncounterType
import com.example.howapp.data.map.LinhDiaPoiEntity
import com.example.howapp.ui.theme.BgDark
import com.example.howapp.ui.theme.ChaosColor
import com.example.howapp.ui.theme.CyanEnergy
import com.example.howapp.ui.theme.GoldTien
import com.example.howapp.ui.theme.RedBlood
import com.example.howapp.ui.theme.SurfaceDark
import com.example.howapp.viewmodel.MapViewModel
import com.example.howapp.viewmodel.PlayerBattleStats
import com.example.howapp.viewmodel.SpawnUiModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import kotlinx.coroutines.delay
import kotlin.math.abs

private const val RADAR_RANGE_METERS = 300.0
private val DEFAULT_FALLBACK_LOCATION = GeoPoint(21.0285, 105.8542)

/** Hệ số nội suy mỗi frame (~30fps): vị trí hiển thị đuổi theo fix GPS trong khoảng 200ms. */
private const val POSITION_LERP_ALPHA = 0.22
/** Lệch quá ~200m thì gán thẳng thay vì trượt — tìm địa danh, Thần Hành, hoặc fix đầu tiên. */
private const val POSITION_SNAP_DEG = 0.002
private const val POSITION_EPSILON_DEG = 1e-7

private fun distanceMetersTo(from: GeoPoint?, spawn: SpawnUiModel): Float {
    if (from == null) return Float.MAX_VALUE
    val results = FloatArray(1)
    Location.distanceBetween(from.latitude, from.longitude, spawn.lat, spawn.lng, results)
    return results[0]
}

/**
 * Giữ vị trí *hiển thị* tách khỏi vị trí GPS thật. GPS về mỗi giây, nhưng marker phải
 * trượt liên tục 60fps mới có cảm giác real-time như Google Maps / Pokémon GO.
 *
 * Cố ý không phải Compose state: nó bị mutate 60 lần/giây, nếu là state thì mỗi frame
 * sẽ kéo theo một lần recomposition toàn màn hình bản đồ.
 */
private class SmoothPositionTracker {
    var displayed: GeoPoint? = null
        private set

    /** Tiến một frame về phía [target]; trả về true nếu vị trí hiển thị đã đổi. */
    fun step(target: GeoPoint?): Boolean {
        if (target == null || !target.latitude.isFinite() || !target.longitude.isFinite()) return false
        val current = displayed
        if (current == null) {
            displayed = target
            return true
        }

        val dLat = target.latitude - current.latitude
        val dLng = target.longitude - current.longitude

        if (abs(dLat) > POSITION_SNAP_DEG || abs(dLng) > POSITION_SNAP_DEG) {
            displayed = target
            return true
        }
        if (abs(dLat) < POSITION_EPSILON_DEG && abs(dLng) < POSITION_EPSILON_DEG) return false

        displayed = GeoPoint(
            current.latitude + dLat * POSITION_LERP_ALPHA,
            current.longitude + dLng * POSITION_LERP_ALPHA
        )
        return true
    }
}

@Composable
fun MapScreen(mapViewModel: MapViewModel, stats: PlayerBattleStats) {
    val mapUiState by mapViewModel.uiState.collectAsState()
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var showCheckDialog by remember { mutableStateOf(false) }
    var showMap3dLockedNotice by remember { mutableStateOf(false) }
    var selectedLinhDiaForNav by remember { mutableStateOf<LinhDiaPoiEntity?>(null) }

    // Chỉ những thực thể trong bán kính radar quanh Đạo Hữu mới được hiển thị/tương tác.
    val spawnsInRadar = remember(mapUiState.nearbySpawns, mapUiState.currentLocation) {
        val loc = mapUiState.currentLocation
        if (loc == null) emptyList() else mapUiState.nearbySpawns.filter { distanceMetersTo(loc, it) <= RADAR_RANGE_METERS }
    }

    val pulseOverlay = remember { RadarPulseOverlay(RADAR_RANGE_METERS) }
    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    val tracker = remember { SmoothPositionTracker() }
    val playerMarkerRef = remember { mutableStateOf<Marker?>(null) }
    val spawnMarkers = remember { mutableListOf<Marker>() }
    var mapSkin by remember { mutableStateOf(MapSkin.LINH_GIOI) }
    val isProgrammaticCameraMove = remember { booleanArrayOf(false) }

    // La bàn: đọc trực tiếp từ tracker trong vòng lặp frame để tránh recompose toàn màn hình 30fps.
    val orientationTracker = rememberArOrientationTracker()

    // Bản đồ mở → định vị chính xác cao 1Hz; rời bản đồ → về chế độ tiết kiệm pin.
    DisposableEffect(Unit) {
        mapViewModel.setMapScreenActive(true)
        onDispose { mapViewModel.setMapScreenActive(false) }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val latestUiState by rememberUpdatedState(mapUiState)

    // Gắn vòng đời Activity/Screen với MapView: nạp và cập nhật lại map ngay khi ON_RESUME
    DisposableEffect(lifecycleOwner, mapViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    val state = latestUiState
                    mapViewRef?.let { map ->
                        map.onResume()
                        val targetCenter = if (state.followMode) {
                            state.mapCameraTarget ?: state.simulatedLocation ?: state.currentLocation ?: state.mapCameraCenter ?: DEFAULT_FALLBACK_LOCATION
                        } else {
                            state.mapCameraCenter ?: state.simulatedLocation ?: state.currentLocation ?: DEFAULT_FALLBACK_LOCATION
                        }
                        isProgrammaticCameraMove[0] = true
                        try {
                            map.controller.setZoom(state.mapZoomLevel)
                            map.controller.setCenter(targetCenter)
                        } finally {
                            isProgrammaticCameraMove[0] = false
                        }
                        map.invalidate()
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    mapViewRef?.let { map ->
                        val center = map.mapCenter?.let { GeoPoint(it.latitude, it.longitude) }
                        if (center != null) {
                            mapViewModel.updateCameraPosition(center, map.zoomLevelDouble)
                        }
                        map.onPause()
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Vòng lặp frame đọc giá trị mới nhất mà không cần khởi động lại effect.
    val targetLocation by rememberUpdatedState(mapUiState.currentLocation)
    val accuracyMeters by rememberUpdatedState(mapUiState.locationAccuracyMeters)
    val followMode by rememberUpdatedState(mapUiState.followMode)

    // Nội suy vị trí + xung radar ở ~30fps khi màn hình đang hoạt động và đang dùng bản đồ 2D.
    LaunchedEffect(lifecycleOwner, mapUiState.map3dEnabled) {
        if (mapUiState.map3dEnabled) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastCenteredPos: GeoPoint? = null
            var lastFollowMode = followMode
            while (true) {
                val moved = tracker.step(targetLocation)
                pulseOverlay.phase = (pulseOverlay.phase + 0.024f) % 1f
                pulseOverlay.center = tracker.displayed
                pulseOverlay.accuracyMeters = accuracyMeters

                val shown = tracker.displayed
                if (shown != null) {
                    if (moved) {
                        playerMarkerRef.value?.position = shown
                    }
                    val needCenter = followMode && (
                        moved ||
                            !lastFollowMode ||
                            lastCenteredPos == null ||
                            abs(shown.latitude - lastCenteredPos.latitude) > POSITION_EPSILON_DEG ||
                            abs(shown.longitude - lastCenteredPos.longitude) > POSITION_EPSILON_DEG
                        )
                    if (needCenter) {
                        mapViewRef?.let { map ->
                            isProgrammaticCameraMove[0] = true
                            try {
                                map.controller.setCenter(shown)
                            } finally {
                                isProgrammaticCameraMove[0] = false
                            }
                            lastCenteredPos = shown
                        }
                    }
                }
                lastFollowMode = followMode

                mapViewRef?.let { map ->
                    val heading = orientationTracker.azimuthDeg
                    val hasHeading = orientationTracker.hasReading
                    if (followMode && hasHeading && heading.isFinite()) {
                        val targetOrientation = -heading
                        if (abs(targetOrientation - map.mapOrientation) > 0.4f) {
                            map.mapOrientation = targetOrientation
                            playerMarkerRef.value?.rotation = heading
                        }
                    } else if (map.mapOrientation != 0f) {
                        map.mapOrientation = 0f
                        playerMarkerRef.value?.rotation = 0f
                    }
                    map.invalidate()
                }
                delay(33)
            }
        }
    }

    LaunchedEffect(lifecycleOwner, mapUiState.pinnedNavTarget?.id) {
        if (mapUiState.pinnedNavTarget == null) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                if (orientationTracker.hasReading && orientationTracker.azimuthDeg.isFinite()) {
                    mapViewModel.updateNavigationCompassHeading(orientationTracker.azimuthDeg)
                }
                delay(500)
            }
        }
    }

    // Camera nhảy tới địa danh vừa tìm hoặc mục tiêu di chuyển — chạy mỗi lần mapCameraTarget đổi.
    LaunchedEffect(mapUiState.mapCameraTarget) {
        mapUiState.mapCameraTarget?.let { target ->
            tracker.step(target)
            playerMarkerRef.value?.position = target
            mapViewRef?.let { map ->
                isProgrammaticCameraMove[0] = true
                try {
                    map.controller.animateTo(target)
                } finally {
                    isProgrammaticCameraMove[0] = false
                }
            }
        }
    }

    // Marker yêu thú + linh địa chỉ dựng lại khi tập hợp đổi, không phải mỗi lần state đổi.
    val spawnSetKey = remember(spawnsInRadar, mapUiState.nearbyLinhDia) {
        spawnsInRadar.joinToString(",") { it.spawnId } + "|" +
            mapUiState.nearbyLinhDia.joinToString(",") { it.osmId }
    }
    LaunchedEffect(spawnSetKey, mapViewRef) {
        val mapView = mapViewRef ?: return@LaunchedEffect
        spawnMarkers.forEach { mapView.overlays.remove(it) }
        spawnMarkers.clear()

        // Linh địa vẽ trước để nằm dưới tao ngộ — chúng là nền của thế giới, không phải mục tiêu.
        mapUiState.nearbyLinhDia.forEach { poi ->
            val type = poi.type ?: return@forEach
            val marker = Marker(mapView).apply {
                position = GeoPoint(poi.lat, poi.lng)
                title = type.displayName
                snippet = poi.realName ?: type.loreText
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                icon = linhDiaMarkerIcon(mapView.context, type.emoji, elementLabelAndColor(type.qi).second.toArgb())
                setOnMarkerClickListener { _, _ ->
                    selectedLinhDiaForNav = poi
                    true
                }
            }
            spawnMarkers.add(marker)
            mapView.overlays.add(marker)
        }

        spawnsInRadar.forEach { spawn ->
            val marker = Marker(mapView).apply {
                position = GeoPoint(spawn.lat, spawn.lng)
                title = spawn.monster.displayName
                snippet = "${spawn.monster.type} · ${spawn.monster.rarity}"
                // Neo ở đáy ảnh: đó là chỗ có bóng đổ, nên bóng nằm đúng toạ độ thật.
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                icon = emojiMarkerIcon(mapView.context, spawn.monster.emoji, rarityColorArgb(spawn.monster.rarity))
                setOnMarkerClickListener { _, _ ->
                    mapViewModel.onEntityTapped(spawn.spawnId, stats)
                    true
                }
            }
            spawnMarkers.add(marker)
            mapView.overlays.add(marker)
        }
        mapView.invalidate()
    }

    Box(Modifier.fillMaxSize()) {

        // --- Tầng thế giới: 3D tự dựng, hoặc tile 2D. Mọi HUD/dialog phía dưới dùng chung. ---
        if (mapUiState.map3dEnabled) {
            Map3DLayer(
                playerLocation = mapUiState.currentLocation,
                heading = 0f,
                spawns = spawnsInRadar,
                worldMapData = mapUiState.worldMapData,
                isLoadingGeometry = mapUiState.isLoadingWorldGeometry,
                onSpawnTapped = { mapViewModel.onEntityTapped(it, stats) },
                modifier = Modifier.fillMaxSize(),
                azimuthProvider = { orientationTracker.azimuthDeg }
            )
        } else {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)

                    // Lifecycle-aware: kích hoạt nạp tile và render ngay khi khởi tạo
                    onResume()

                    // Khôi phục mức thu phóng và vị trí trung tâm từ ViewModel ngay khi khởi tạo
                    val restoredZoom = mapUiState.mapZoomLevel
                    val restoredCenter = if (mapUiState.followMode) {
                        mapUiState.mapCameraTarget ?: mapUiState.simulatedLocation ?: mapUiState.currentLocation ?: mapUiState.mapCameraCenter ?: DEFAULT_FALLBACK_LOCATION
                    } else {
                        mapUiState.mapCameraCenter ?: mapUiState.simulatedLocation ?: mapUiState.currentLocation ?: DEFAULT_FALLBACK_LOCATION
                    }
                    isProgrammaticCameraMove[0] = true
                    try {
                        controller.setZoom(restoredZoom)
                        controller.setCenter(restoredCenter)
                    } finally {
                        isProgrammaticCameraMove[0] = false
                    }
                    tracker.step(restoredCenter)

                    overlays.add(pulseOverlay)

                    // Marker của Đạo Hữu tồn tại suốt vòng đời bản đồ; mỗi frame chỉ đổi toạ độ.
                    val playerMarker = Marker(this).apply {
                        title = "Vị trí của Đạo Hữu"
                        val playerPos = mapUiState.simulatedLocation ?: mapUiState.currentLocation ?: restoredCenter
                        position = playerPos
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        icon = playerMarkerIcon(context, CyanEnergy.toArgb())
                    }
                    overlays.add(playerMarker)
                    playerMarkerRef.value = playerMarker

                    applyMapSkin(this, MapSkin.LINH_GIOI)

                    // Lắng nghe sự kiện di chuyển và thu phóng để lưu trữ trạng thái camera vào ViewModel.
                    // Bỏ qua khi đang dịch chuyển bằng code để tránh vòng lặp StateFlow <-> MapView.
                    addMapListener(object : MapListener {
                        override fun onScroll(event: ScrollEvent?): Boolean {
                            if (isProgrammaticCameraMove[0]) return false
                            val center = mapCenter?.let { GeoPoint(it.latitude, it.longitude) } ?: return false
                            mapViewModel.updateCameraPosition(center, zoomLevelDouble, userInitiated = false)
                            return false
                        }

                        override fun onZoom(event: ZoomEvent?): Boolean {
                            if (isProgrammaticCameraMove[0]) return false
                            val center = mapCenter?.let { GeoPoint(it.latitude, it.longitude) } ?: return false
                            val zoom = event?.zoomLevel ?: zoomLevelDouble
                            mapViewModel.updateCameraPosition(center, zoom, userInitiated = false)
                            return false
                        }
                    })

                    // Người chơi tự kéo bản đồ thì thôi bám theo, tránh giật về mỗi giây.
                    setOnTouchListener { _, event ->
                        if (event.action == MotionEvent.ACTION_MOVE) mapViewModel.onUserPannedMap()
                        false
                    }
                    mapViewRef = this

                    // Kích hoạt nạp tile và vẽ bản đồ ngay lập tức dựa trên ViewModel state
                    post { invalidate() }
                }
            },
            update = { _ -> },
            onRelease = { mapView ->
                runCatching {
                    val currentCenter = mapView.mapCenter?.let { GeoPoint(it.latitude, it.longitude) }
                    if (currentCenter != null) {
                        mapViewModel.updateCameraPosition(currentCenter, mapView.zoomLevelDouble)
                    }
                }
                spawnMarkers.clear()
                playerMarkerRef.value = null
                mapViewRef = null
                mapView.setOnTouchListener(null)
                runCatching { mapView.overlays.clear() }
                runCatching { mapView.onPause() }
                runCatching { mapView.onDetach() }
            }
        )

        }

        // --- Lớp khí quyển: sương linh khí + vignette, vẽ đè lên bản đồ nhưng dưới mọi nút.
        // Không nhận sự kiện chạm nên không ảnh hưởng việc bấm vào marker. ---
        if (mapSkin == MapSkin.LINH_GIOI && !mapUiState.map3dEnabled) {
            MapAtmosphereOverlay(Modifier.fillMaxSize())
        }

        LaunchedEffect(mapSkin) {
            mapViewRef?.let { applyMapSkin(it, mapSkin) }
        }

        // --- Nhãn địa danh: ưu tiên linh địa thật, chỉ lùi về tên sinh theo toạ độ khi không có ---
        val standing = mapUiState.standingInLinhDia
        val standingType = standing?.type
        if (standingType != null) {
            val accent = elementLabelAndColor(standingType.qi).second
            Column(
                Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
                    .background(Color.Black.copy(0.62f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "${standingType.emoji} ${standingType.displayName}",
                    color = accent, fontSize = 14.sp, fontWeight = FontWeight.Black
                )
                standing.realName?.let {
                    Text(it, color = Color.White.copy(0.8f), fontSize = 10.sp)
                }
                Text(
                    "Tu luyện tại đây ×${"%.2f".format(standingType.cultivationBonus)}" +
                        " · Cơ duyên ×${"%.2f".format(standingType.rarityBonus)}",
                    color = GoldTien, fontSize = 10.sp, fontWeight = FontWeight.Bold
                )
            }
        } else {
            mapUiState.currentRegionName?.let { name ->
                Box(
                    Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
                        .background(Color.Black.copy(0.5f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Đang ở: $name", color = GoldTien, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        if (mapUiState.isDiscoveringLinhDia) {
                            Spacer(Modifier.width(6.dp))
                            Text("· đang dò linh địa", color = CyanEnergy, fontSize = 9.sp)
                        }
                    }
                }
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
            // Bản đồ 3D đang bị khoá bằng cờ tính năng (xem MapFeatureFlags). Vẫn hiện nút ở
            // trạng thái khoá để phân biệt "tạm chưa dùng được" với "đã bị bỏ".
            if (com.example.howapp.data.map.MapFeatureFlags.WORLD_GEOMETRY_3D_ENABLED) {
                MapToolButton(
                    icon = if (mapUiState.map3dEnabled) Icons.Default.Landscape else Icons.Default.Layers,
                    tint = if (mapUiState.map3dEnabled) GoldTien else Color.Gray
                ) {
                    mapViewModel.setMap3dEnabled(!mapUiState.map3dEnabled)
                }
            } else {
                MapToolButton(icon = Icons.Default.Lock, tint = Color.Gray) {
                    showMap3dLockedNotice = true
                }
            }
            Spacer(Modifier.width(8.dp))
            if (!mapUiState.map3dEnabled) {
                MapToolButton(
                    icon = if (mapSkin == MapSkin.LINH_GIOI) Icons.Default.AutoAwesome else Icons.Default.Map,
                    tint = if (mapSkin == MapSkin.LINH_GIOI) GoldTien else Color.Gray
                ) {
                    mapSkin = if (mapSkin == MapSkin.LINH_GIOI) MapSkin.PHAM_GIOI else MapSkin.LINH_GIOI
                }
                Spacer(Modifier.width(8.dp))
            }
            MapToolButton(
                icon = Icons.Default.MyLocation,
                tint = if (mapUiState.followMode) CyanEnergy else Color.Gray
            ) { mapViewModel.recenterToMe() }
        }

        // --- Chỉ báo độ chính xác định vị ---
        Box(
            Modifier.align(Alignment.TopEnd).padding(top = 118.dp, end = 12.dp)
                .background(Color.Black.copy(0.5f), RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            val accuracy = mapUiState.locationAccuracyMeters
            val (label, color) = when {
                mapUiState.simulationMode -> "Thần Hành" to GoldTien
                accuracy == null -> "Đang định vị..." to Color.Gray
                accuracy <= 15f -> "GPS ±${accuracy.toInt()}m" to CyanEnergy
                accuracy <= 50f -> "GPS ±${accuracy.toInt()}m" to GoldTien
                else -> "GPS yếu ±${accuracy.toInt()}m" to Color(0xFFFF6B6B)
            }
            Text(label, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }

        // --- Truy Tung Mi Band (kiểu Gnavi) ---
        val activeNav = mapUiState.activeNavUpdate
        if (activeNav != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 114.dp, start = 12.dp, end = 112.dp)
                    .widthIn(max = 320.dp)
                    .testTag("gnavi_active_nav_hud"),
                color = SurfaceDark.copy(alpha = 0.92f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, CyanEnergy.copy(alpha = 0.7f))
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = activeNav.arrow,
                        color = CyanEnergy,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${activeNav.distanceMeters}m • ${activeNav.targetEmoji} ${activeNav.targetName}",
                            color = ChaosColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${activeNav.directionLabel} (~${activeNav.etaMinutes}p)",
                            color = GoldTien,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { mapViewModel.clearNavigationTarget() },
                        modifier = Modifier.testTag("gnavi_stop_nav_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.gnavi_map_stop_track),
                            tint = RedBlood,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        } else {
            Surface(
                onClick = {
                    val pinned = mapViewModel.pinNearestNavigationTarget()
                    if (!pinned) {
                        Toast.makeText(
                            context,
                            "Chưa có Yêu Thú hoặc Linh Địa gần đây để Truy Tung.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 114.dp, start = 12.dp)
                    .heightIn(min = 48.dp)
                    .testTag("gnavi_pin_nearest_button"),
                color = SurfaceDark.copy(alpha = 0.85f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, CyanEnergy.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.NearMe,
                        contentDescription = stringResource(R.string.gnavi_map_pin_track),
                        tint = CyanEnergy,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.gnavi_map_pin_track),
                        color = CyanEnergy,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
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

        // --- Cụm chế độ tương tác ---
        Column(
            Modifier.align(Alignment.BottomEnd).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MapToolButton(
                icon = Icons.Default.Sensors,
                tint = if (mapUiState.autoInteractEnabled) CyanEnergy else Color.Gray,
                onClick = { mapViewModel.setAutoInteractEnabled(!mapUiState.autoInteractEnabled) }
            )
            Text(
                if (mapUiState.autoInteractEnabled) "Tự Cảm Ứng: BẬT" else "Tự Cảm Ứng: TẮT",
                color = if (mapUiState.autoInteractEnabled) CyanEnergy else Color.Gray,
                fontSize = 9.sp
            )
            Spacer(Modifier.height(10.dp))
            MapToolButton(
                icon = Icons.Default.ViewInAr,
                tint = if (mapUiState.arCombatEnabled) GoldTien else Color.Gray,
                onClick = { mapViewModel.setArCombatEnabled(!mapUiState.arCombatEnabled) }
            )
            Text(
                if (mapUiState.arCombatEnabled) "Đấu AR: BẬT" else "Đấu AR: TẮT",
                color = if (mapUiState.arCombatEnabled) GoldTien else Color.Gray,
                fontSize = 9.sp
            )
        }

        // --- Thông báo vừa tự động cảm ứng được thực thể ---
        mapUiState.autoInteractNotice?.let { notice ->
            LaunchedEffect(notice) {
                delay(2600)
                mapViewModel.dismissAutoInteractNotice()
            }
            Box(
                Modifier.align(Alignment.Center).offset(y = (-140).dp)
                    .background(CyanEnergy.copy(0.2f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(notice, color = CyanEnergy, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // --- Dialogs / overlay theo trạng thái ---
        selectedLinhDiaForNav?.let { poi ->
            val type = poi.type
            val displayTitle = poi.realName?.takeIf { it.isNotBlank() } ?: type?.displayName ?: "Linh Địa"
            AlertDialog(
                onDismissRequest = { selectedLinhDiaForNav = null },
                title = { Text("${type?.emoji ?: "⛩️"} $displayTitle") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        type?.let {
                            Text(it.loreText, fontSize = 12.sp)
                            Text(
                                "Tu luyện ×${"%.2f".format(it.cultivationBonus)} · Cơ duyên ×${"%.2f".format(it.rarityBonus)}",
                                color = GoldTien,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            "Ghim Truy Tung để đẩy mũi tên chỉ hướng và rung mốc 100m → 40m → 15m lên Mi Band 9.",
                            fontSize = 11.sp
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            mapViewModel.pinNavigationTarget(
                                id = "poi:${poi.osmId}",
                                name = displayTitle,
                                emoji = type?.emoji ?: "⛩️",
                                lat = poi.lat,
                                lng = poi.lng
                            )
                            selectedLinhDiaForNav = null
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("gnavi_pin_linhdia_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = CyanEnergy)
                    ) {
                        Text(
                            stringResource(R.string.gnavi_map_pin_track),
                            color = BgDark,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { selectedLinhDiaForNav = null }) {
                        Text("ĐÓNG", color = Color.Gray)
                    }
                }
            )
        }

        if (showCheckDialog) {
            val loc = mapUiState.currentLocation
            AlertDialog(
                onDismissRequest = { showCheckDialog = false },
                confirmButton = { TextButton(onClick = { showCheckDialog = false }) { Text("ĐÓNG", color = GoldTien) } },
                title = { Text(mapUiState.currentRegionName ?: "Chưa xác định vị trí") },
                text = {
                    Column {
                        Text("Tọa độ: ${loc?.latitude?.let { "%.5f".format(it) } ?: "--"}, ${loc?.longitude?.let { "%.5f".format(it) } ?: "--"}")
                        Text(
                            "Sai số: " + (mapUiState.locationAccuracyMeters?.let { "±${it.toInt()}m" } ?: "chưa rõ") +
                                " · Tốc độ: ${"%.1f".format(mapUiState.speedMetersPerSecond * 3.6f)} km/h"
                        )
                        Text(
                            "Chế độ: " + if (mapUiState.simulationMode) "Thần Hành (giả lập)" else "Định vị chính xác cao (1s)",
                            fontSize = 11.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("Yêu Thú: ${spawnsInRadar.count { it.monster.type == EncounterType.YEU_THU }}")
                        Text("Linh Thú: ${spawnsInRadar.count { it.monster.type == EncounterType.LINH_THU }}")
                        Text("Kỳ Ngộ/Bí Cảnh: ${spawnsInRadar.count { it.monster.type == EncounterType.KY_NGO || it.monster.type == EncounterType.BI_CANH }}")
                        Spacer(Modifier.height(8.dp))
                        Text("Linh địa quanh đây: ${mapUiState.nearbyLinhDia.size}", fontSize = 11.sp)
                        Text(
                            "Máy chủ bản đồ: ${com.example.howapp.data.map.OverpassClient.lastDiagnostic}",
                            fontSize = 9.sp,
                            color = Color.Gray
                        )
                    }
                }
            )
        }

        if (showMap3dLockedNotice) {
            AlertDialog(
                onDismissRequest = { showMap3dLockedNotice = false },
                confirmButton = {
                    TextButton(onClick = { showMap3dLockedNotice = false }) {
                        Text("ĐÃ HIỂU", color = GoldTien)
                    }
                },
                title = { Text("Địa Hình 3D Tạm Khoá") },
                text = {
                    Text(
                        "Bản đồ 3D đã dựng xong nhưng nguồn dữ liệu địa hình (Overpass API công " +
                            "cộng) chưa đủ tin cậy — dịch vụ tình nguyện, giới hạn tần suất theo IP. " +
                            "Sẽ mở lại khi có nguồn địa hình riêng.\n\n" +
                            "Bản đồ 2D và toàn bộ tính năng khác không bị ảnh hưởng."
                    )
                }
            )
        }

        mapUiState.worldGeometryError?.let { error ->
            AlertDialog(
                onDismissRequest = { mapViewModel.dismissWorldGeometryError() },
                confirmButton = {
                    TextButton(onClick = { mapViewModel.retryWorldGeometry() }) {
                        Text("THỬ LẠI", color = GoldTien)
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        mapViewModel.dismissWorldGeometryError()
                        mapViewModel.setMap3dEnabled(false)
                    }) {
                        Text("VỀ BẢN ĐỒ 2D", color = Color.Gray)
                    }
                },
                title = { Text("Khai Mở Địa Hình Thất Bại") },
                text = { Text(error) }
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
            BackHandler { mapViewModel.dismissCaptureDialog() }
            val spawn = mapUiState.nearbySpawns.firstOrNull { it.spawnId == mapUiState.selectedSpawnId }
            if (spawn != null) {
                CaptureDialog(
                    spawn = spawn,
                    captureResult = mapUiState.captureResult,
                    distanceMeters = distanceMetersTo(mapUiState.currentLocation, spawn),
                    buaThuPhucCount = mapUiState.currency?.buaThuPhuc ?: 0,
                    onAttempt = { mapViewModel.resolveCapture(spawn.spawnId, stats.per, stats.luk) },
                    onDismiss = { mapViewModel.dismissCaptureDialog() },
                    onArAttempt = { mapViewModel.startArCapture(spawn.spawnId, stats.per, stats.luk) }
                )
            }
        }

        mapUiState.resourceRewardSpawnId?.let { spawnId ->
            BackHandler { mapViewModel.dismissResourceReward() }
            val spawn = mapUiState.nearbySpawns.firstOrNull { it.spawnId == spawnId }
            if (spawn != null) {
                ResourceRewardDialog(
                    spawn = spawn,
                    onCollect = { mapViewModel.collectResourceReward(spawnId) },
                    onDismiss = { mapViewModel.dismissResourceReward() },
                    onArOpen = { mapViewModel.startArRealmOpening(spawnId) }
                )
            }
        }

        mapUiState.battleState?.let { battle ->
            BackHandler {
                if (battle.outcome != null) mapViewModel.dismissBattleResult()
                else mapViewModel.fleeBattle()
            }
            if (battle.arMode) {
                ArBattleScreen(
                    battle = battle,
                    stats = stats,
                    onUseSkill = { mapViewModel.useSkill(it, stats) },
                    onMonsterStrike = { dodged -> mapViewModel.arMonsterStrike(stats, dodged) },
                    onFlee = { mapViewModel.fleeBattle() },
                    onDismiss = { mapViewModel.dismissBattleResult() }
                )
            } else {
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
