package com.example.howapp.viewmodel

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.howapp.ar.ArKind
import com.example.howapp.ar.ArOutcome
import com.example.howapp.ar.ArSession
import com.example.howapp.data.BandNotificationManager
import com.example.howapp.data.BuffType
import com.example.howapp.data.GnaviNavigationTracker
import com.example.howapp.data.QiType
import com.example.howapp.data.map.CurrencyType
import com.example.howapp.data.map.DailyQuest
import com.example.howapp.data.map.DailyQuestEntity
import com.example.howapp.data.map.EncounterType
import com.example.howapp.data.map.EquipmentCatalog
import com.example.howapp.data.map.EquipmentDef
import com.example.howapp.data.map.EquipmentEntity
import com.example.howapp.data.map.PillDef
import com.example.howapp.data.map.PillEffectEntity
import com.example.howapp.data.map.PillStockEntity
import com.example.howapp.data.map.GeocodingService
import com.example.howapp.data.map.LinhDiaPoiEntity
import com.example.howapp.data.map.LinhThuEntity
import com.example.howapp.data.map.MapTileEntity
import com.example.howapp.data.map.MapTileGrid
import com.example.howapp.data.map.LocationTrackingService
import com.example.howapp.data.map.MapDao
import com.example.howapp.data.map.MapFeatureFlags
import com.example.howapp.data.map.MonsterCatalog
import com.example.howapp.data.map.MonsterDefinition
import com.example.howapp.data.map.OverpassMapDataSource
import com.example.howapp.gdx.map.WorldMapData
import com.example.howapp.data.map.PlayerCurrencyEntity
import com.example.howapp.data.map.SpawnEntity
import com.example.howapp.data.map.SpawnStatus
import com.example.howapp.data.map.StatType
import com.example.howapp.utils.BattleCalculator
import com.example.howapp.utils.ElementSystem
import com.example.howapp.utils.LinhDiaSpawnGenerator
import com.example.howapp.utils.LinhDiaNamer
import com.example.howapp.utils.RealmSystem
import com.example.howapp.utils.SpawnGenerator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.util.GeoPoint
import java.time.LocalDate
import kotlin.math.abs
import kotlin.random.Random

private val DEFAULT_FALLBACK_LOCATION = GeoPoint(21.0285, 105.8542) // Hà Nội — dùng khi chưa có GPS fix
private const val SIMULATED_STEP_DEG = 0.0003 // ~30m mỗi lần bấm D-Pad

data class SpawnUiModel(
    val spawnId: String,
    val monster: MonsterDefinition,
    val lat: Double,
    val lng: Double
)

data class PinnedNavTarget(
    val id: String,
    val name: String,
    val emoji: String,
    val lat: Double,
    val lng: Double
)

data class MapUiState(
    val hasFineLocationPermission: Boolean = false,
    val hasBackgroundLocationPermission: Boolean = false,
    val currentLocation: GeoPoint? = null,
    val mapCameraTarget: GeoPoint? = null,
    val mapCameraCenter: GeoPoint? = null,
    val mapZoomLevel: Double = 18.0,
    val currentRegionName: String? = null,
    val simulationMode: Boolean = false,
    val simulatedLocation: GeoPoint? = null,
    val nearbySpawns: List<SpawnUiModel> = emptyList(),
    val caughtPets: List<LinhThuEntity> = emptyList(),
    val equippedStatBonuses: Map<StatType, Float> = emptyMap(),
    val currency: PlayerCurrencyEntity? = null,
    val selectedSpawnId: String? = null,
    val showCaptureDialog: Boolean = false,
    val captureResult: Boolean? = null,
    val resourceRewardSpawnId: String? = null,
    val battleState: BattleUiState? = null,
    val searchError: String? = null,
    val dailyQuest: DailyQuestEntity? = null,
    /** EXP nhiệm vụ chờ CultivationViewModel cộng vào tu vi (xem CultivationScreen). */
    val questExpToGrant: Float = 0f,
    /** Ngũ hành + thiên thời + buff do CultivationViewModel cung cấp, dùng khi tính sát thương. */
    val combatContext: BattleCalculator.CombatContext = BattleCalculator.CombatContext(),
    val petSlots: Int = 1,
    val equipError: String? = null,
    /** Sai số định vị do hệ thống báo, dùng để hiển thị vòng độ chính xác trên bản đồ. */
    val locationAccuracyMeters: Float? = null,
    val speedMetersPerSecond: Float = 0f,
    /** Bản đồ có tự đi theo Đạo Hữu hay không; tắt khi người chơi tự kéo bản đồ. */
    val followMode: Boolean = true,
    /** Phiên AR đang mở; null là đang ở chế độ thường. */
    val arSession: ArSession? = null,
    /** Spawn gắn với phiên AR, để biết cộng thưởng cho ai khi phù chú thành công. */
    val arSpawnId: String? = null,
    /** Tự động tương tác khi Đạo Hữu đi tới sát thực thể, không cần chạm vào marker. */
    val autoInteractEnabled: Boolean = true,
    /** Giao đấu diễn ra trong Cảnh Giới AR thay vì hộp thoại thường. */
    val arCombatEnabled: Boolean = false,
    /** Chỉ số mới nhất do CultivationViewModel đẩy sang — cần cho tự động khởi trận. */
    val playerStats: PlayerBattleStats? = null,
    /** Thông báo ngắn khi vừa tự động tương tác với thực thể nào. */
    val autoInteractNotice: String? = null,
    /** Bản đồ 3D tự dựng bằng libGDX thay cho tile phẳng. */
    val map3dEnabled: Boolean = false,
    val worldMapData: WorldMapData? = null,
    val isLoadingWorldGeometry: Boolean = false,
    val worldGeometryError: String? = null,
    /** Linh địa thật đã phát hiện quanh Đạo Hữu. */
    val nearbyLinhDia: List<LinhDiaPoiEntity> = emptyList(),
    val isDiscoveringLinhDia: Boolean = false,
    /** Linh địa Đạo Hữu đang đứng trong phạm vi, quyết định hệ số tu luyện tại chỗ. */
    val standingInLinhDia: LinhDiaPoiEntity? = null,
    // --- Túi đồ ---
    val equipment: List<EquipmentEntity> = emptyList(),
    val pills: List<PillStockEntity> = emptyList(),
    val pillEffects: PillEffectEntity = PillEffectEntity(),
    /** Thông báo ngắn sau khi mua/cường hoá/luyện đan — thành công hay thiếu tài nguyên. */
    val inventoryNotice: String? = null,
    /** Mục tiêu đang ghim Truy Tung kiểu Gnavi sang Mi Band 9. */
    val pinnedNavTarget: PinnedNavTarget? = null,
    val activeNavUpdate: GnaviNavigationTracker.NavUpdate? = null
) {
    /** Chỉ số cộng từ trang bị đang mang, đã tính cấp cường hoá. */
    val equippedStatBonusesFromGear: Map<StatType, Float>
        get() = equipment.filter { it.equipped }
            .flatMap { item ->
                item.def?.bonusesAt(item.upgradeLevel)?.entries?.map { it.key to it.value } ?: emptyList()
            }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, values) -> values.sum() }

    fun pillCount(pill: PillDef): Int = pills.firstOrNull { it.defId == pill.name }?.count ?: 0
}

class MapViewModel(
    private val appContext: Context,
    private val mapDao: MapDao
) : ViewModel() {

    private val _uiState = MutableStateFlow(MapUiState())
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    /** Toàn bộ linh địa đã lưu trên máy; state chỉ giữ phần gần Đạo Hữu để UI khỏi phình. */
    private var allKnownPois: List<LinhDiaPoiEntity> = emptyList()
    private var lastTravelBearingDeg: Float? = null
    private var compassHeadingDeg: Float? = null
    private var lastNavPushSnapshot: GnaviNavigationTracker.LastPushSnapshot? = null

    private fun launchSafely(tag: String, block: suspend () -> Unit): kotlinx.coroutines.Job =
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("MapViewModel", "$tag failed: ${e.message}")
            }
        }

    init {
        viewModelScope.launch {
            mapDao.observeCaughtPets()
                .catch { Log.w("MapViewModel", "observeCaughtPets error: ${it.message}") }
                .collect { pets ->
                    val bonuses = pets.filter { it.equipped }
                        .mapNotNull { pet ->
                            MonsterCatalog.byId(pet.monsterDefId)?.statBonusType?.let { type ->
                                type to (MonsterCatalog.byId(pet.monsterDefId)?.statBonusAmount ?: 0f)
                            }
                        }
                        .groupBy({ it.first }, { it.second })
                        .mapValues { (_, amounts) -> amounts.sum() }
                    _uiState.update { it.copy(caughtPets = pets, equippedStatBonuses = bonuses) }
                }
        }
        viewModelScope.launch {
            mapDao.observeActiveSpawns()
                .catch { Log.w("MapViewModel", "observeActiveSpawns error: ${it.message}") }
                .collect { spawns ->
                    val models = spawns.mapNotNull { spawn ->
                        MonsterCatalog.byId(spawn.monsterDefId)?.let { def ->
                            SpawnUiModel(spawn.spawnId, def, spawn.lat, spawn.lng)
                        }
                    }
                    _uiState.update { it.copy(nearbySpawns = models) }
                    _uiState.value.currentLocation?.let { loc ->
                        notifyNearbySpawnsForBand(loc, models)
                    }
                }
        }
        viewModelScope.launch {
            mapDao.observeCurrency()
                .catch { Log.w("MapViewModel", "observeCurrency error: ${it.message}") }
                .collect { currency ->
                    _uiState.update { it.copy(currency = currency) }
                }
        }
        launchSafely("seedCurrencyIfAbsent") { mapDao.seedCurrencyIfAbsent() }
        viewModelScope.launch {
            mapDao.observeDailyQuest()
                .catch { Log.w("MapViewModel", "observeDailyQuest error: ${it.message}") }
                .collect { quest ->
                    _uiState.update { it.copy(dailyQuest = quest) }
                }
        }
        launchSafely("ensureQuestDay") { ensureQuestDay() }
        viewModelScope.launch {
            mapDao.observeEquipment()
                .catch { Log.w("MapViewModel", "observeEquipment error: ${it.message}") }
                .collect { items ->
                    _uiState.update { it.copy(equipment = items) }
                }
        }
        viewModelScope.launch {
            mapDao.observePills()
                .catch { Log.w("MapViewModel", "observePills error: ${it.message}") }
                .collect { stock ->
                    _uiState.update { it.copy(pills = stock) }
                }
        }
        viewModelScope.launch {
            mapDao.observePillEffects()
                .catch { Log.w("MapViewModel", "observePillEffects error: ${it.message}") }
                .collect { effects ->
                    _uiState.update { it.copy(pillEffects = effects ?: PillEffectEntity()) }
                }
        }
        launchSafely("seedPillEffects") {
            if (mapDao.getPillEffects() == null) mapDao.upsertPillEffects(PillEffectEntity())
        }
        viewModelScope.launch {
            mapDao.observeAllPois()
                .catch { Log.w("MapViewModel", "observeAllPois error: ${it.message}") }
                .collect { pois ->
                    allKnownPois = pois
                    _uiState.value.currentLocation?.let { loc ->
                        refreshLinhDiaProximityAsync(loc, pois)
                    }
                    launchSafely("refreshLinhDiaSpawns") {
                        withContext(Dispatchers.IO) {
                            refreshLinhDiaSpawns(_uiState.value.nearbyLinhDia)
                        }
                    }
                }
        }
        viewModelScope.launch {
            LocationTrackingService.currentLocation
                .catch { Log.w("MapViewModel", "currentLocation error: ${it.message}") }
                .collect { location ->
                    if (!_uiState.value.simulationMode) {
                        location?.let {
                            if (!it.latitude.isFinite() || !it.longitude.isFinite()) return@let
                            val newAcc = if (it.hasAccuracy() && it.accuracy.isFinite()) it.accuracy else null
                            val newSpeed = if (it.hasSpeed() && it.speed.isFinite()) it.speed else 0f
                            val cur = _uiState.value
                            if (cur.locationAccuracyMeters != newAcc || cur.speedMetersPerSecond != newSpeed) {
                                _uiState.update { state ->
                                    state.copy(
                                        locationAccuracyMeters = newAcc,
                                        speedMetersPerSecond = newSpeed
                                    )
                                }
                            }
                            if (it.hasBearing() && it.speed >= 0.8f && it.bearing.isFinite()) {
                                lastTravelBearingDeg = it.bearing
                            }
                            setEffectiveLocation(GeoPoint(it.latitude, it.longitude))
                        }
                    }
                }
        }
        refreshPermissionState()
    }

    fun refreshPermissionState() {
        val fineGranted = ContextCompat.checkSelfPermission(
            appContext, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val backgroundGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                appContext, Manifest.permission.ACCESS_BACKGROUND_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            fineGranted
        }

        val current = _uiState.value
        if (current.hasFineLocationPermission != fineGranted || current.hasBackgroundLocationPermission != backgroundGranted) {
            _uiState.update { it.copy(hasFineLocationPermission = fineGranted, hasBackgroundLocationPermission = backgroundGranted) }
        }
        if (fineGranted) LocationTrackingService.start(appContext)
    }

    fun onFineLocationPermissionResult(granted: Boolean) {
        val backgroundImplied = granted && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
        _uiState.update {
            it.copy(
                hasFineLocationPermission = granted,
                hasBackgroundLocationPermission = it.hasBackgroundLocationPermission || backgroundImplied
            )
        }
        if (granted) LocationTrackingService.start(appContext)
    }

    fun onBackgroundLocationPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasBackgroundLocationPermission = granted) }
        if (granted) LocationTrackingService.start(appContext)
    }

    private fun setEffectiveLocation(point: GeoPoint) {
        if (!point.latitude.isFinite() || !point.longitude.isFinite()) return
        val prev = _uiState.value.currentLocation
        val movedMeaningfully = prev == null ||
            abs(point.latitude - prev.latitude) >= 1e-6 ||
            abs(point.longitude - prev.longitude) >= 1e-6
        if (movedMeaningfully) {
            _uiState.update { current ->
                current.copy(
                    currentLocation = point,
                    currentRegionName = LinhDiaNamer.nameFor(point.latitude, point.longitude),
                    mapCameraCenter = if (current.followMode || current.mapCameraCenter == null) point else current.mapCameraCenter
                )
            }
        }
        launchSafely("refreshSpawnsForLocation") {
            withContext(Dispatchers.IO) {
                refreshSpawnsForLocation(point.latitude, point.longitude)
            }
        }
        refreshLinhDiaProximityAsync(point, allKnownPois)
        // Phải sinh tao ngộ ngay khi vào tầm một linh địa đã biết sẵn, chứ không chờ Room phát lại.
        launchSafely("refreshLinhDiaSpawns") {
            withContext(Dispatchers.IO) {
                refreshLinhDiaSpawns(_uiState.value.nearbyLinhDia)
            }
        }
        maybeAutoInteract(point)
        notifyNearbySpawnsForBand(point, _uiState.value.nearbySpawns)
        updatePinnedNavigationForLocation(point)
        ensureWorldGeometry(point)
        discoverLinhDia(point)
    }

    // --- Tự động tương tác khi đến sát thực thể ---

    /** Đủ gần để coi như đã "chạm" vào thực thể trên bản đồ. */
    private val autoInteractRadiusMeters = 25f

    /**
     * Ngưỡng an toàn: nhanh hơn tốc độ đi bộ/chạy bộ (≈ 18 km/h) thì gần như chắc chắn
     * Đạo Hữu đang ngồi trên xe. Tự động mở trận đấu lúc đó vừa nguy hiểm vừa vô nghĩa
     * (đi qua mất rồi), nên chỉ hiển thị chứ không tự khởi động.
     */
    private val autoInteractMaxSpeedMps = 5f

    /** Thực thể đã tự động tương tác rồi thì không kích hoạt lại, tránh mở dialog liên tục. */
    private val autoInteractedSpawnIds = mutableSetOf<String>()

    private fun maybeAutoInteract(point: GeoPoint) {
        val state = _uiState.value
        if (!state.autoInteractEnabled) return
        // Không chen ngang khi đang có việc khác trên màn hình.
        if (state.battleState != null || state.arSession != null ||
            state.showCaptureDialog || state.resourceRewardSpawnId != null
        ) return
        if (state.speedMetersPerSecond > autoInteractMaxSpeedMps) return
        val stats = state.playerStats ?: return

        val nearest = state.nearbySpawns
            .filter { it.spawnId !in autoInteractedSpawnIds }
            .map { it to distanceMeters(point, it.lat, it.lng) }
            .filter { it.second <= autoInteractRadiusMeters }
            .minByOrNull { it.second }
            ?.first ?: return

        autoInteractedSpawnIds.add(nearest.spawnId)
        _uiState.update {
            it.copy(
                autoInteractNotice = "Đã cảm ứng được ${nearest.monster.displayName} ngay bên cạnh!"
            )
        }
        onEntityTapped(nearest.spawnId, stats)
    }

    private fun distanceMeters(from: GeoPoint, lat: Double, lng: Double): Double {
        val results = FloatArray(1)
        Location.distanceBetween(from.latitude, from.longitude, lat, lng, results)
        return results[0].toDouble()
    }

    fun setAutoInteractEnabled(enabled: Boolean) {
        _uiState.update { it.copy(autoInteractEnabled = enabled) }
    }

    // --- Linh địa: địa điểm thật hoá cơ duyên ---

    /** Chỉ hiển thị/sinh tao ngộ cho linh địa trong phạm vi này. */
    private val linhDiaVisibleRadiusMeters = 500.0

    /** Đứng trong phạm vi này thì được hưởng hệ số tu luyện của linh địa. */
    private val linhDiaInfluenceRadiusMeters = 60.0

    private val tilesBeingFetched = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    /**
     * Tải linh địa cho ô hiện tại và 8 ô lân cận, nhưng **chỉ những ô chưa từng tải**.
     *
     * Đây là điểm khác căn bản so với cách tải theo bán kính: ô là cố định nên một ô đã tải là
     * xong vĩnh viễn, dùng lại được mãi và chạy offline. Tải theo bán kính thì mỗi lần dịch
     * chuyển lại tải chồng lấn và không bao giờ tái dùng được kết quả cũ.
     */
    private var linhDiaJob: kotlinx.coroutines.Job? = null

    private fun discoverLinhDia(at: GeoPoint) {
        if (!MapFeatureFlags.LINH_DIA_DISCOVERY_ENABLED) return
        if (linhDiaJob?.isActive == true) return

        linhDiaJob = viewModelScope.launch {
            // Chỉ ô đang đứng, **một ô mỗi lần gọi**. Bản trước tải cả 9 ô lân cận liên tiếp,
            // cộng với truy vấn hình học là 10 yêu cầu trong vài giây — Overpass chặn ngay bằng
            // 429, và thứ bị hy sinh lại chính là địa hình mà người chơi đang chờ xem.
            // Các ô lân cận sẽ tự được tải khi Đạo Hữu bước sang, chậm hơn nhưng không bị chặn.
            val tileKey = MapTileGrid.keyFor(at.latitude, at.longitude)
            if (!tilesBeingFetched.add(tileKey)) return@launch

            try {
                if (mapDao.getTileState(tileKey) != null) return@launch

                // Nhường đường cho hình học: nếu bản đồ 3D đang tải địa hình thì chờ, vì
                // địa hình là thứ đang hiển thị còn POI thì không ai thấy đang thiếu.
                if (_uiState.value.isLoadingWorldGeometry) return@launch

                _uiState.update { it.copy(isDiscoveringLinhDia = true) }
                when (val result = OverpassMapDataSource.fetchPois(tileKey)) {
                    is OverpassMapDataSource.Outcome.Success -> {
                        if (result.data.isNotEmpty()) mapDao.insertPois(result.data)
                        // Chỉ ghi nhận ô đã tải khi thành công; thất bại thì để lần sau thử lại.
                        mapDao.upsertTileState(
                            MapTileEntity(tileKey, System.currentTimeMillis(), result.data.size)
                        )
                    }
                    is OverpassMapDataSource.Outcome.Error ->
                        Log.w("MapViewModel", "Dò linh địa ô $tileKey thất bại: ${result.message}")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("MapViewModel", "discoverLinhDia failed: ${e.message}")
            } finally {
                tilesBeingFetched.remove(tileKey)
                _uiState.update { it.copy(isDiscoveringLinhDia = false) }
            }
        }
    }

    private var proximityJob: kotlinx.coroutines.Job? = null

    /** Lọc linh địa theo khoảng cách trên Dispatchers.Default và chỉ cập nhật state nếu tập POI đổi. */
    private fun refreshLinhDiaProximityAsync(at: GeoPoint, allPois: List<LinhDiaPoiEntity>) {
        if (allPois.isEmpty() && _uiState.value.nearbyLinhDia.isEmpty() && _uiState.value.standingInLinhDia == null) return
        proximityJob?.cancel()
        proximityJob = launchSafely("refreshLinhDiaProximity") {
            val (nearby, standing) = withContext(Dispatchers.Default) {
                val filtered = allPois.filter {
                    distanceMeters(at, it.lat, it.lng) <= linhDiaVisibleRadiusMeters
                }
                val stand = filtered
                    .map { it to distanceMeters(at, it.lat, it.lng) }
                    .filter { it.second <= linhDiaInfluenceRadiusMeters }
                    .minByOrNull { it.second }
                    ?.first
                filtered to stand
            }
            val current = _uiState.value
            val sameNearby = current.nearbyLinhDia.size == nearby.size &&
                current.nearbyLinhDia.map { it.osmId } == nearby.map { it.osmId }
            val sameStanding = current.standingInLinhDia?.osmId == standing?.osmId
            if (!sameNearby || !sameStanding) {
                _uiState.update { it.copy(nearbyLinhDia = nearby, standingInLinhDia = standing) }
                if (!sameStanding && standing != null) {
                    BandNotificationManager.notifyEnterLinhDia(appContext, standing)
                }
            }
        }
    }

    /** Báo rung sang Mi Band 9 khi có Yêu Thú/Linh Thú/Kỳ Ngộ trong bán kính 80m (chống spam bên trong BandNotificationManager). */
    private fun notifyNearbySpawnsForBand(location: GeoPoint, spawns: List<SpawnUiModel>) {
        if (spawns.isEmpty() || !BandNotificationManager.isEnabled(appContext)) return
        val closest = spawns
            .map { it to distanceMeters(location, it.lat, it.lng) }
            .filter { it.second <= 80.0 }
            .minByOrNull { it.second }
            ?: return
        BandNotificationManager.notifyNearbyEncounter(
            context = appContext,
            spawnId = closest.first.spawnId,
            monster = closest.first.monster,
            distanceMeters = closest.second.toInt()
        )
    }

    fun updateNavigationCompassHeading(headingDeg: Float?) {
        compassHeadingDeg = if (headingDeg != null && headingDeg.isFinite()) headingDeg else null
        val pinned = _uiState.value.pinnedNavTarget ?: return
        val loc = _uiState.value.currentLocation ?: return
        val nav = GnaviNavigationTracker.compute(
            targetId = pinned.id,
            targetName = pinned.name,
            targetEmoji = pinned.emoji,
            fromLat = loc.latitude,
            fromLng = loc.longitude,
            toLat = pinned.lat,
            toLng = pinned.lng,
            userHeadingDeg = compassHeadingDeg ?: lastTravelBearingDeg
        )
        val prev = _uiState.value.activeNavUpdate
        if (prev == null || prev.arrow != nav.arrow || kotlin.math.abs(prev.distanceMeters - nav.distanceMeters) >= 2) {
            _uiState.update { it.copy(activeNavUpdate = nav) }
        }
    }

    fun pinNavigationTarget(id: String, name: String, emoji: String, lat: Double, lng: Double) {
        if (!lat.isFinite() || !lng.isFinite()) return
        val target = PinnedNavTarget(id = id, name = name, emoji = emoji, lat = lat, lng = lng)
        lastNavPushSnapshot = null
        _uiState.update { it.copy(pinnedNavTarget = target) }
        _uiState.value.currentLocation?.let { updatePinnedNavigationForLocation(it) }
    }

    fun pinNearestNavigationTarget(): Boolean {
        val loc = _uiState.value.currentLocation ?: return false
        val nearestSpawn = _uiState.value.nearbySpawns
            .minByOrNull { distanceMeters(loc, it.lat, it.lng) }
        val nearestPoi = _uiState.value.nearbyLinhDia
            .minByOrNull { distanceMeters(loc, it.lat, it.lng) }

        val spawnDist = nearestSpawn?.let { distanceMeters(loc, it.lat, it.lng) } ?: Double.MAX_VALUE
        val poiDist = nearestPoi?.let { distanceMeters(loc, it.lat, it.lng) } ?: Double.MAX_VALUE

        return when {
            nearestSpawn != null && spawnDist <= poiDist -> {
                pinNavigationTarget(
                    id = "spawn:${nearestSpawn.spawnId}",
                    name = nearestSpawn.monster.displayName,
                    emoji = nearestSpawn.monster.emoji,
                    lat = nearestSpawn.lat,
                    lng = nearestSpawn.lng
                )
                true
            }
            nearestPoi != null -> {
                val displayName = nearestPoi.realName?.takeIf { it.isNotBlank() }
                    ?: nearestPoi.type?.displayName
                    ?: "Linh Địa"
                pinNavigationTarget(
                    id = "poi:${nearestPoi.osmId}",
                    name = displayName,
                    emoji = nearestPoi.type?.emoji ?: "⛩️",
                    lat = nearestPoi.lat,
                    lng = nearestPoi.lng
                )
                true
            }
            else -> false
        }
    }

    fun clearNavigationTarget() {
        lastNavPushSnapshot = null
        _uiState.update { it.copy(pinnedNavTarget = null, activeNavUpdate = null) }
        BandNotificationManager.clearGnaviNavigation(appContext)
    }

    private fun updatePinnedNavigationForLocation(location: GeoPoint) {
        val pinned = _uiState.value.pinnedNavTarget ?: return
        val nav = GnaviNavigationTracker.compute(
            targetId = pinned.id,
            targetName = pinned.name,
            targetEmoji = pinned.emoji,
            fromLat = location.latitude,
            fromLng = location.longitude,
            toLat = pinned.lat,
            toLng = pinned.lng,
            userHeadingDeg = compassHeadingDeg ?: lastTravelBearingDeg
        )
        _uiState.update { it.copy(activeNavUpdate = nav) }

        val gnaviEnabled = appContext.getSharedPreferences("CultivationPrefs", Context.MODE_PRIVATE)
            .getBoolean(com.example.howapp.data.WatchSyncProtocol.PREF_GNAVI_ENABLED, true)
        if (!gnaviEnabled) return

        val now = System.currentTimeMillis()
        val (shouldPush, shouldVibrate) = GnaviNavigationTracker.evaluatePush(lastNavPushSnapshot, nav, now)
        if (shouldPush) {
            BandNotificationManager.updateGnaviNavigation(appContext, nav, shouldVibrate)
            lastNavPushSnapshot = GnaviNavigationTracker.LastPushSnapshot(
                targetId = nav.targetId,
                distanceMeters = nav.distanceMeters,
                arrow = nav.arrow,
                milestone = nav.milestone,
                timestampMs = now
            )
        }
    }

    /**
     * Sinh tao ngộ neo vào linh địa, chạy song song với spawn nền theo ô lưới.
     * Dùng cùng mốc thời gian 30 phút để cả hai nguồn xoay vòng đồng bộ.
     */
    private suspend fun refreshLinhDiaSpawns(pois: List<LinhDiaPoiEntity>) {
        if (pois.isEmpty()) return
        val now = System.currentTimeMillis()
        val bucket = SpawnGenerator.timeBucketFor(now)
        val expiresAt = SpawnGenerator.bucketEndMillis(bucket)

        pois.forEach { poi ->
            val spawn = LinhDiaSpawnGenerator.generateFor(poi, bucket) ?: return@forEach
            if (mapDao.getSpawn(spawn.spawnId) != null) return@forEach
            mapDao.insertSpawnIfAbsent(
                SpawnEntity(
                    spawnId = spawn.spawnId,
                    monsterDefId = spawn.monsterDefId,
                    lat = spawn.lat,
                    lng = spawn.lng,
                    expiresAtEpochMillis = expiresAt,
                    status = SpawnStatus.ACTIVE.name
                )
            )
        }
    }

    /** Hệ số tu luyện tại chỗ đang đứng — CultivationScreen đọc để cộng vào EXP. */
    fun currentLinhDiaCultivationBonus(): Float =
        _uiState.value.standingInLinhDia?.type?.cultivationBonus ?: 1f

    // --- Hình học thế giới cho bản đồ 3D ---

    /** Bán kính tải quanh Đạo Hữu. Lớn hơn thì thấy xa hơn nhưng mesh nặng và Overpass chậm. */
    private val worldGeometryRadiusMeters = 420

    /** Đi xa tâm đã tải quá ngưỡng này mới tải lại — Overpass có giới hạn tần suất. */
    private val worldGeometryRefetchMeters = 260.0

    private var worldGeometryJob: kotlinx.coroutines.Job? = null

    fun setMap3dEnabled(enabled: Boolean) {
        if (!MapFeatureFlags.WORLD_GEOMETRY_3D_ENABLED) {
            _uiState.update { it.copy(map3dEnabled = false) }
            return
        }
        _uiState.update { it.copy(map3dEnabled = enabled, worldGeometryError = null) }
        if (enabled) _uiState.value.currentLocation?.let { ensureWorldGeometry(it) }
    }

    fun dismissWorldGeometryError() {
        _uiState.update { it.copy(worldGeometryError = null) }
    }

    /**
     * Tải hình học nếu chưa có, hoặc nếu Đạo Hữu đã rời xa tâm đã tải. Không bao giờ chạy
     * hai lần song song: một chuyến Overpass mất vài giây và trả về hàng nghìn đỉnh.
     */
    private fun ensureWorldGeometry(at: GeoPoint) {
        if (!MapFeatureFlags.WORLD_GEOMETRY_3D_ENABLED) return
        val state = _uiState.value
        if (!state.map3dEnabled) return
        if (worldGeometryJob?.isActive == true) return

        val loaded = state.worldMapData
        if (loaded != null) {
            val moved = distanceMeters(at, loaded.centerLat, loaded.centerLng)
            if (moved < worldGeometryRefetchMeters) return
        }

        worldGeometryJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingWorldGeometry = true, worldGeometryError = null) }
            try {
                when (val result = OverpassMapDataSource.fetch(at.latitude, at.longitude, worldGeometryRadiusMeters)) {
                    is OverpassMapDataSource.Outcome.Success ->
                        _uiState.update {
                            it.copy(isLoadingWorldGeometry = false, worldMapData = result.data)
                        }

                    is OverpassMapDataSource.Outcome.Error ->
                        _uiState.update {
                            it.copy(isLoadingWorldGeometry = false, worldGeometryError = result.message)
                        }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoadingWorldGeometry = false, worldGeometryError = e.message ?: "Lỗi tải địa hình")
                }
            }
        }
    }

    /** Cho phép thử lại sau khi lỗi, không cần đi lại đủ 260m để kích hoạt. */
    fun retryWorldGeometry() {
        _uiState.value.currentLocation?.let {
            _uiState.update { state -> state.copy(worldGeometryError = null) }
            ensureWorldGeometry(it)
        }
    }

    fun setArCombatEnabled(enabled: Boolean) {
        _uiState.update { it.copy(arCombatEnabled = enabled) }
    }

    fun dismissAutoInteractNotice() {
        _uiState.update { it.copy(autoInteractNotice = null) }
    }

    /** CultivationScreen đẩy chỉ số sang để tự động khởi trận không cần chờ người chơi chạm. */
    fun updatePlayerStats(stats: PlayerBattleStats) {
        if (_uiState.value.playerStats == stats) return
        _uiState.update { it.copy(playerStats = stats) }
    }

    /**
     * Ở chế độ PRECISE, vị trí về mỗi giây. Sinh spawn lại mỗi lần là vô nghĩa (kết quả
     * chỉ phụ thuộc ô 200m và mốc 30 phút) và sẽ đánh vào DB 60 lần/phút, nên chỉ chạy
     * khi thực sự đổi ô hoặc sang mốc thời gian mới.
     */
    private var lastSpawnRefreshKey: Pair<SpawnGenerator.CellId, Long>? = null

    private suspend fun refreshSpawnsForLocation(lat: Double, lng: Double) {
        val now = System.currentTimeMillis()
        val bucket = SpawnGenerator.timeBucketFor(now)
        val cell = SpawnGenerator.cellIdFor(lat, lng)
        val expiresAt = SpawnGenerator.bucketEndMillis(bucket)

        val key = cell to bucket
        if (lastSpawnRefreshKey == key) return
        lastSpawnRefreshKey = key

        SpawnGenerator.neighborCells(cell).forEach { neighborCell ->
            SpawnGenerator.generateCandidates(neighborCell, bucket).forEach { seed ->
                val existing = mapDao.getSpawn(seed.spawnId)
                if (existing == null) {
                    mapDao.insertSpawnIfAbsent(
                        SpawnEntity(
                            spawnId = seed.spawnId,
                            monsterDefId = seed.monsterDefId,
                            lat = seed.lat,
                            lng = seed.lng,
                            expiresAtEpochMillis = expiresAt,
                            status = SpawnStatus.ACTIVE.name
                        )
                    )
                }
            }
        }
        mapDao.purgeExpiredSpawns(now)
    }

    // --- Thần Hành (giả lập di chuyển để test) ---

    fun toggleSimulationMode(enabled: Boolean) {
        if (enabled) {
            val seed = _uiState.value.currentLocation ?: DEFAULT_FALLBACK_LOCATION
            _uiState.update { it.copy(simulationMode = true, simulatedLocation = seed, mapCameraTarget = seed, mapCameraCenter = seed, followMode = true) }
            setEffectiveLocation(seed)
        } else {
            val current = LocationTrackingService.currentLocation.value?.let { GeoPoint(it.latitude, it.longitude) } ?: DEFAULT_FALLBACK_LOCATION
            _uiState.update { it.copy(simulationMode = false, simulatedLocation = null, mapCameraTarget = current, mapCameraCenter = current, followMode = true) }
            setEffectiveLocation(current)
        }
    }

    fun moveSimulated(dLatSteps: Int, dLngSteps: Int) {
        if (!_uiState.value.simulationMode) return
        val current = _uiState.value.simulatedLocation ?: _uiState.value.currentLocation ?: DEFAULT_FALLBACK_LOCATION
        val moved = GeoPoint(
            current.latitude + dLatSteps * SIMULATED_STEP_DEG,
            current.longitude + dLngSteps * SIMULATED_STEP_DEG
        )
        _uiState.update { it.copy(simulatedLocation = moved, mapCameraTarget = moved, mapCameraCenter = moved, followMode = true) }
        setEffectiveLocation(moved)
    }

    // --- Điều khiển bản đồ ---

    fun recenterToMe() {
        val target = _uiState.value.simulatedLocation ?: _uiState.value.currentLocation ?: DEFAULT_FALLBACK_LOCATION
        _uiState.update { it.copy(mapCameraTarget = target, mapCameraCenter = target, followMode = true) }
    }

    /** Người chơi tự kéo bản đồ thì ngừng tự động bám theo, tránh giật về mỗi lần có fix mới. */
    fun onUserPannedMap() {
        if (_uiState.value.followMode) _uiState.update { it.copy(followMode = false) }
    }

    /** Cập nhật vị trí trung tâm và mức thu phóng của MapView để lưu trữ trạng thái camera. */
    fun updateCameraPosition(center: GeoPoint, zoom: Double, userInitiated: Boolean = false) {
        if (!center.latitude.isFinite() || !center.longitude.isFinite()) return
        val safeZoom = (if (zoom.isFinite()) zoom else 18.0).coerceIn(3.0, 21.0)
        val current = _uiState.value
        val curCenter = current.mapCameraCenter
        val centerUnchanged = curCenter != null &&
            abs(curCenter.latitude - center.latitude) < 1e-5 &&
            abs(curCenter.longitude - center.longitude) < 1e-5
        val zoomUnchanged = abs(safeZoom - current.mapZoomLevel) < 0.02
        val followUnchanged = !userInitiated || !current.followMode
        if (centerUnchanged && zoomUnchanged && followUnchanged) return
        _uiState.update { state ->
            state.copy(
                mapCameraCenter = center,
                mapZoomLevel = safeZoom,
                followMode = if (userInitiated) false else state.followMode
            )
        }
    }

    /** Lưu trữ vị trí trung tâm và mức thu phóng khi người dùng cuộn hoặc phóng to/thu nhỏ bản đồ. */
    fun onMapScrolledOrZoomed(center: GeoPoint, zoom: Double) {
        if (!center.latitude.isFinite() || !center.longitude.isFinite()) return
        val safeZoom = (if (zoom.isFinite()) zoom else 18.0).coerceIn(3.0, 21.0)
        _uiState.update { current ->
            current.copy(
                mapCameraCenter = center,
                mapZoomLevel = safeZoom,
                followMode = false
            )
        }
    }

    /**
     * Bản đồ mở → định vị chính xác cao 1Hz; đóng → về chế độ tiết kiệm pin.
     * Chỉ gọi từ vòng đời của MapScreen.
     * Lưu ý: Không ép đặt lại followMode hay mapCameraTarget tại đây để đảm bảo trạng thái camera
     * (vị trí trung tâm và mức thu phóng) được khôi phục chính xác khi chuyển đổi tab hoặc điều hướng.
     */
    fun setMapScreenActive(active: Boolean) {
        if (!_uiState.value.hasFineLocationPermission) return
        LocationTrackingService.setMode(
            appContext,
            if (active) LocationTrackingService.TrackingMode.PRECISE
            else LocationTrackingService.TrackingMode.ECO
        )
    }

    fun searchPlace(query: String) {
        if (query.isBlank()) return
        launchSafely("searchPlace") {
            val result = GeocodingService.search(query, appContext.packageName)
            if (result == null) {
                _uiState.update { it.copy(searchError = "Không tìm thấy địa danh \"$query\"") }
                return@launchSafely
            }
            if (_uiState.value.simulationMode) {
                _uiState.update { it.copy(simulatedLocation = result, mapCameraTarget = result, mapCameraCenter = result, searchError = null, followMode = true) }
                setEffectiveLocation(result)
            } else {
                _uiState.update { it.copy(mapCameraTarget = result, mapCameraCenter = result, searchError = null, followMode = false) }
            }
        }
    }

    fun dismissSearchError() {
        _uiState.update { it.copy(searchError = null) }
    }

    // --- Nhật Khoá (nhiệm vụ hằng ngày) ---

    private fun todayKey(): String = LocalDate.now().toString()

    /**
     * Đảm bảo hàng Nhật Khoá tồn tại và thuộc đúng ngày hôm nay. Được gọi trước mọi
     * lần ghi tiến độ, nên nếu app mở xuyên qua nửa đêm thì nhiệm vụ vẫn reset đúng lúc.
     */
    private suspend fun ensureQuestDay() {
        val today = todayKey()
        mapDao.insertDailyQuestIfAbsent(DailyQuestEntity(dateKey = today))
        val current = mapDao.getDailyQuest()
        if (current != null && current.dateKey != today) mapDao.resetDailyQuest(today)
    }

    /** Bước chân hôm nay do CultivationViewModel (Health Connect) cung cấp. */
    fun reportDailySteps(steps: Int) {
        if (steps <= 0) return
        launchSafely("reportDailySteps") {
            ensureQuestDay()
            mapDao.setDailyQuestSteps(steps)
        }
    }

    /** Gọi khi một lần luyện hoá linh khí hoàn tất. */
    fun reportCultivationSession() {
        launchSafely("reportCultivationSession") {
            ensureQuestDay()
            mapDao.incrementCultivationSessions()
        }
    }

    fun claimQuestReward(quest: DailyQuest) {
        launchSafely("claimQuestReward") {
            ensureQuestDay()
            // Xác thực lại trên DB thay vì tin vào state của UI, tránh nhận thưởng hai lần.
            val progress = mapDao.getDailyQuest() ?: return@launchSafely
            if (!quest.canClaim(progress)) return@launchSafely

            mapDao.markDailyQuestClaimed(quest.bit)
            when (quest.rewardCurrency) {
                CurrencyType.LINH_THACH -> mapDao.addLinhThach(quest.rewardAmount)
                CurrencyType.YEU_DAN -> mapDao.addYeuDan(quest.rewardAmount)
                CurrencyType.BUA_THU_PHUC -> mapDao.addBuaThuPhuc(quest.rewardAmount)
                null -> {}
            }
            _uiState.update { it.copy(questExpToGrant = it.questExpToGrant + quest.rewardExp) }
        }
    }

    /** CultivationScreen gọi sau khi đã cộng EXP vào tu vi. */
    fun consumeQuestExp() {
        _uiState.update { it.copy(questExpToGrant = 0f) }
    }

    // --- Bách Bảo Lâu & Lô Đỉnh: chỗ tiêu Linh Thạch và Yêu Đan ---

    fun dismissInventoryNotice() {
        _uiState.update { it.copy(inventoryNotice = null) }
    }

    private fun notice(message: String) {
        _uiState.update { it.copy(inventoryNotice = message) }
    }

    fun buyEquipment(defId: String, playerLevel: Int) {
        val def = EquipmentCatalog.byId(defId) ?: return
        val linhThach = _uiState.value.currency?.linhThach ?: 0

        if (playerLevel < def.requiredLevel) {
            notice("${def.displayName} cần cảnh giới cấp ${def.requiredLevel} mới dùng nổi.")
            return
        }
        if (linhThach < def.priceLinhThach) {
            notice("Thiếu ${def.priceLinhThach - linhThach} Linh Thạch để mua ${def.displayName}.")
            return
        }

        launchSafely("buyEquipment") {
            mapDao.addLinhThach(-def.priceLinhThach)
            mapDao.insertEquipment(
                EquipmentEntity(
                    defId = def.id,
                    slot = def.slot.name,
                    acquiredAtEpochMillis = System.currentTimeMillis()
                )
            )
            notice("Đã thu về ${def.displayName}.")
        }
    }

    fun upgradeEquipment(uid: Long) {
        launchSafely("upgradeEquipment") {
            val item = mapDao.getEquipment(uid) ?: return@launchSafely
            val def = item.def ?: return@launchSafely

            if (item.upgradeLevel >= EquipmentDef.MAX_UPGRADE_LEVEL) {
                notice("${def.displayName} đã cường hoá tới giới hạn.")
                return@launchSafely
            }
            val cost = def.upgradeCost(item.upgradeLevel)
            val linhThach = _uiState.value.currency?.linhThach ?: 0
            if (linhThach < cost) {
                notice("Cường hoá cần $cost Linh Thạch, còn thiếu ${cost - linhThach}.")
                return@launchSafely
            }

            mapDao.addLinhThach(-cost)
            mapDao.incrementUpgradeLevel(uid)
            notice("${def.displayName} cường hoá lên cấp ${item.upgradeLevel + 1}.")
        }
    }

    fun toggleEquipmentEquipped(uid: Long) {
        launchSafely("toggleEquipmentEquipped") {
            val item = mapDao.getEquipment(uid) ?: return@launchSafely
            if (item.equipped) {
                mapDao.setEquipmentEquipped(uid, false)
            } else {
                // Bỏ món cùng vị trí trước rồi mới mang món mới.
                mapDao.clearSlot(item.slot)
                mapDao.setEquipmentEquipped(uid, true)
            }
        }
    }

    fun craftPill(pill: PillDef, playerLevel: Int) {
        val currency = _uiState.value.currency
        val yeuDan = currency?.yeuDan ?: 0
        val linhThach = currency?.linhThach ?: 0

        if (playerLevel < pill.requiredLevel) {
            notice("${pill.displayName} cần cảnh giới cấp ${pill.requiredLevel} mới luyện được.")
            return
        }
        if (yeuDan < pill.costYeuDan) {
            notice("Luyện ${pill.displayName} cần ${pill.costYeuDan} Yêu Đan, còn thiếu ${pill.costYeuDan - yeuDan}.")
            return
        }
        if (linhThach < pill.costLinhThach) {
            notice("Luyện ${pill.displayName} cần ${pill.costLinhThach} Linh Thạch, còn thiếu ${pill.costLinhThach - linhThach}.")
            return
        }

        launchSafely("craftPill") {
            mapDao.addYeuDan(-pill.costYeuDan)
            mapDao.addLinhThach(-pill.costLinhThach)
            val current = mapDao.getPillStock(pill.name)?.count ?: 0
            mapDao.upsertPillStock(PillStockEntity(pill.name, current + 1))
            notice("Lô đỉnh mở ra, thu được một viên ${pill.displayName}.")
        }
    }

    /**
     * Uống đan: chuyển một viên từ kho sang một lá cờ hiệu ứng đang chờ. Cờ chỉ bị tiêu khi
     * hành động tương ứng thật sự xảy ra, nên không bao giờ mất đan mà không được gì.
     */
    fun consumePill(pill: PillDef) {
        launchSafely("consumePill") {
            val stock = mapDao.getPillStock(pill.name)?.count ?: 0
            if (stock <= 0) {
                notice("Không còn ${pill.displayName} trong túi.")
                return@launchSafely
            }
            val effects = mapDao.getPillEffects() ?: PillEffectEntity()
            val alreadyActive = when (pill) {
                PillDef.TU_KHI_DAN -> effects.expBoostActive
                PillDef.NGUNG_THAN_DAN -> effects.captureBoostActive
                PillDef.PHA_CANH_DAN -> effects.tribulationShieldActive
            }
            if (alreadyActive) {
                notice("Dược lực ${pill.displayName} còn chưa tan, uống thêm là phí.")
                return@launchSafely
            }

            mapDao.upsertPillStock(PillStockEntity(pill.name, stock - 1))
            mapDao.upsertPillEffects(
                when (pill) {
                    PillDef.TU_KHI_DAN -> effects.copy(expBoostActive = true)
                    PillDef.NGUNG_THAN_DAN -> effects.copy(captureBoostActive = true)
                    PillDef.PHA_CANH_DAN -> effects.copy(tribulationShieldActive = true)
                }
            )
            notice("${pill.displayName} đã hoá thành dược lực: ${pill.effectText}.")
        }
    }

    /** CultivationViewModel gọi khi luyện công — trả hệ số EXP rồi tiêu cờ nếu có. */
    fun consumeExpBoostIfActive(): Float {
        if (!_uiState.value.pillEffects.expBoostActive) return 1f
        launchSafely("consumeExpBoostIfActive") {
            mapDao.getPillEffects()?.let { mapDao.upsertPillEffects(it.copy(expBoostActive = false)) }
        }
        return 1.5f
    }

    /** Trả true nếu Phá Cảnh Đan đang có hiệu lực, và tiêu nó. */
    fun consumeTribulationShieldIfActive(): Boolean {
        if (!_uiState.value.pillEffects.tribulationShieldActive) return false
        launchSafely("consumeTribulationShieldIfActive") {
            mapDao.getPillEffects()?.let {
                mapDao.upsertPillEffects(it.copy(tribulationShieldActive = false))
            }
        }
        return true
    }

    private fun consumeCaptureBoostIfActive(): Float {
        if (!_uiState.value.pillEffects.captureBoostActive) return 0f
        launchSafely("consumeCaptureBoostIfActive") {
            mapDao.getPillEffects()?.let {
                mapDao.upsertPillEffects(it.copy(captureBoostActive = false))
            }
        }
        return 0.20f
    }

    // --- Linh Thú Các ---

    fun togglePetEquipped(uid: Long, equipped: Boolean) {
        val state = _uiState.value
        if (equipped) {
            val alreadyEquipped = state.caughtPets.count { it.equipped }
            if (alreadyEquipped >= state.petSlots) {
                _uiState.update {
                    it.copy(
                        equipError = "Cảnh giới hiện tại chỉ ngự được ${state.petSlots} linh thú. " +
                            "Đột phá Đại Cảnh Giới để mở thêm slot."
                    )
                }
                return
            }
        }
        launchSafely("togglePetEquipped") { mapDao.setPetEquipped(uid, equipped) }
    }

    fun dismissEquipError() {
        _uiState.update { it.copy(equipError = null) }
    }

    /** Slot linh thú phụ thuộc cảnh giới, mà cấp độ do CultivationViewModel giữ. */
    fun updatePetSlots(level: Int) {
        val slots = RealmSystem.petSlotsForLevel(level)
        if (_uiState.value.petSlots == slots) return
        _uiState.update { it.copy(petSlots = slots) }
    }

    // --- Thu Phục (tốn Bùa Thu Phục) ---

    fun resolveCapture(spawnId: String, perStat: Float, lukStat: Float) {
        val spawn = _uiState.value.nearbySpawns.firstOrNull { it.spawnId == spawnId } ?: return
        if ((_uiState.value.currency?.buaThuPhuc ?: 0) <= 0) return
        val pillBonus = consumeCaptureBoostIfActive()
        launchSafely("resolveCapture") {
            mapDao.addBuaThuPhuc(-1)
            val statBonus = ((perStat + lukStat) / 2f) / 100f
            val chance = (1f - spawn.monster.baseCaptureDifficulty + statBonus + pillBonus)
                .coerceIn(0.05f, 0.95f)
            val success = Random.nextFloat() < chance
            _uiState.update { it.copy(captureResult = success) }
            if (success) {
                mapDao.insertCaughtPet(
                    LinhThuEntity(
                        monsterDefId = spawn.monster.id,
                        caughtAtEpochMillis = System.currentTimeMillis(),
                        caughtAtLat = spawn.lat,
                        caughtAtLng = spawn.lng
                    )
                )
                mapDao.updateSpawnStatus(spawnId, SpawnStatus.CAPTURED.name)
                ensureQuestDay()
                mapDao.incrementPetsCaptured()
            }
        }
    }

    fun dismissCaptureDialog() {
        _uiState.update { it.copy(showCaptureDialog = false, selectedSpawnId = null, captureResult = null) }
    }

    // --- Cảnh Giới AR ---

    /** Mở AR để thu phục linh thú (thay cho thu phục thường), giữ nguyên yêu cầu về bùa và tầm 50m. */
    fun startArCapture(spawnId: String, perStat: Float, lukStat: Float) {
        val spawn = _uiState.value.nearbySpawns.firstOrNull { it.spawnId == spawnId } ?: return
        if ((_uiState.value.currency?.buaThuPhuc ?: 0) <= 0) return
        val statBonus = ((perStat + lukStat) / 2f) / 100f
        _uiState.update {
            it.copy(
                showCaptureDialog = false,
                arSpawnId = spawnId,
                arSession = ArSession(
                    kind = ArKind.THU_PHUC,
                    monster = spawn.monster,
                    baseSuccessChance = (1f - spawn.monster.baseCaptureDifficulty + statBonus).coerceIn(0.05f, 0.95f)
                )
            )
        }
    }

    /** Mở AR để khai mở bí cảnh/kỳ ngộ. */
    fun startArRealmOpening(spawnId: String) {
        val spawn = _uiState.value.nearbySpawns.firstOrNull { it.spawnId == spawnId } ?: return
        _uiState.update {
            it.copy(
                resourceRewardSpawnId = null,
                arSpawnId = spawnId,
                arSession = ArSession(
                    kind = ArKind.KHAI_BI_CANH,
                    monster = spawn.monster
                )
            )
        }
    }

    /** Triệu hồi một linh thú đã thu phục ra xem trong AR, không có thử thách. */
    fun startArSummon(monsterDefId: String) {
        val def = MonsterCatalog.byId(monsterDefId) ?: return
        _uiState.update {
            it.copy(
                arSpawnId = null,
                arSession = ArSession(kind = ArKind.TRIEU_HOI, monster = def)
            )
        }
    }

    fun dismissArSession() {
        _uiState.update { it.copy(arSession = null, arSpawnId = null) }
    }

    /**
     * Xử lý kết quả phù chú. Vẽ đúng phù không đảm bảo thành công tuyệt đối với thu phục —
     * độ chuẩn nét vẽ cộng thêm vào tỉ lệ cơ bản, nên AR là lợi thế chứ không phải cửa sau.
     */
    fun resolveArOutcome(outcome: ArOutcome) {
        val session = _uiState.value.arSession ?: return
        val spawnId = _uiState.value.arSpawnId

        if (!outcome.success) {
            _uiState.update { it.copy(arSession = null, arSpawnId = null) }
            return
        }

        when (session.kind) {
            ArKind.TRIEU_HOI -> _uiState.update { it.copy(arSession = null, arSpawnId = null) }

            ArKind.THU_PHUC -> {
                // Spawn có thể đã hết hạn trong lúc Đạo Hữu còn đang vẽ phù — phải đóng
                // phiên AR, nếu không người chơi bị kẹt lại trong camera.
                val spawn = spawnId?.let { id -> _uiState.value.nearbySpawns.firstOrNull { it.spawnId == id } }
                if (spawnId == null || spawn == null) {
                    _uiState.update { it.copy(arSession = null, arSpawnId = null) }
                    return
                }
                val pillBonus = consumeCaptureBoostIfActive()
                launchSafely("resolveArOutcomeCapture") {
                    mapDao.addBuaThuPhuc(-1)
                    // Nét vẽ chuẩn cộng tối đa +25% tỉ lệ thu phục, cộng thêm dược lực nếu có.
                    val chance = (session.baseSuccessChance + outcome.accuracy * 0.25f + pillBonus)
                        .coerceIn(0.05f, 0.98f)
                    val success = Random.nextFloat() < chance
                    if (success) {
                        mapDao.insertCaughtPet(
                            LinhThuEntity(
                                monsterDefId = spawn.monster.id,
                                caughtAtEpochMillis = System.currentTimeMillis(),
                                caughtAtLat = spawn.lat,
                                caughtAtLng = spawn.lng
                            )
                        )
                        mapDao.updateSpawnStatus(spawnId, SpawnStatus.CAPTURED.name)
                        ensureQuestDay()
                        mapDao.incrementPetsCaptured()
                    }
                    // Quay lại dialog thu phục thường để hiện kết quả, dùng luôn UI đã có.
                    _uiState.update {
                        it.copy(
                            arSession = null,
                            arSpawnId = null,
                            selectedSpawnId = spawnId,
                            showCaptureDialog = true,
                            captureResult = success
                        )
                    }
                }
            }

            ArKind.KHAI_BI_CANH -> {
                _uiState.update { it.copy(arSession = null, arSpawnId = null) }
                spawnId?.let { collectResourceReward(it) }
            }
        }
    }

    // --- Kỳ Ngộ & Linh Dược (nhặt thưởng tức thì) ---

    fun collectResourceReward(spawnId: String) {
        val spawn = _uiState.value.nearbySpawns.firstOrNull { it.spawnId == spawnId } ?: return
        launchSafely("collectResourceReward") {
            when (spawn.monster.rewardCurrency) {
                CurrencyType.LINH_THACH -> mapDao.addLinhThach(spawn.monster.rewardAmount)
                CurrencyType.YEU_DAN -> mapDao.addYeuDan(spawn.monster.rewardAmount)
                CurrencyType.BUA_THU_PHUC -> mapDao.addBuaThuPhuc(spawn.monster.rewardAmount)
                null -> {}
            }
            mapDao.updateSpawnStatus(spawnId, SpawnStatus.CAPTURED.name)
            ensureQuestDay()
            mapDao.incrementResourcesGathered()
        }
        _uiState.update { it.copy(resourceRewardSpawnId = null) }
    }

    fun dismissResourceReward() {
        _uiState.update { it.copy(resourceRewardSpawnId = null) }
    }

    // --- Điều hướng khi chạm vào một thực thể trên bản đồ ---
    // stats chỉ thực sự dùng cho nhánh YEU_THU (khởi tạo trận đấu); vô hại khi truyền cho các loại khác.

    fun onEntityTapped(spawnId: String, stats: PlayerBattleStats) {
        val spawn = _uiState.value.nearbySpawns.firstOrNull { it.spawnId == spawnId } ?: return
        when (spawn.monster.type) {
            EncounterType.YEU_THU -> startBattle(spawnId, stats)
            EncounterType.LINH_THU -> _uiState.update {
                it.copy(selectedSpawnId = spawnId, showCaptureDialog = true, captureResult = null)
            }
            EncounterType.KY_NGO, EncounterType.BI_CANH -> _uiState.update {
                it.copy(resourceRewardSpawnId = spawnId)
            }
        }
    }

    // --- Trảm Yêu Trừ Ma (turn-based) ---

    /** Ngũ hành/thiên thời/buff nằm ở CultivationViewModel, được đẩy sang đây từ CultivationScreen. */
    fun updateCombatContext(playerElement: QiType, weatherQi: QiType?, buffs: Set<BuffType>) {
        val next = BattleCalculator.CombatContext(
            playerElement = playerElement,
            weatherQi = weatherQi,
            buffs = buffs
        )
        if (_uiState.value.combatContext == next) return
        _uiState.update { it.copy(combatContext = next) }
    }

    private fun equippedPetDefs(): List<MonsterDefinition> =
        _uiState.value.caughtPets.filter { it.equipped }.mapNotNull { MonsterCatalog.byId(it.monsterDefId) }

    private fun startBattle(spawnId: String, stats: PlayerBattleStats) {
        val spawn = _uiState.value.nearbySpawns.firstOrNull { it.spawnId == spawnId } ?: return
        if (spawn.monster.type != EncounterType.YEU_THU) return
        val maxHp = BattleCalculator.battleMaxHp(stats)
        val maxMp = BattleCalculator.battleMaxMp(stats)
        val monsterMaxHp = BattleCalculator.monsterMaxHp(spawn.monster)
        val pets = equippedPetDefs()
        val context = _uiState.value.combatContext
        val arMode = _uiState.value.arCombatEnabled

        val openingLog = mutableListOf("${spawn.monster.displayName} xuất hiện, sẵn sàng giao đấu!")
        openingLog.add(
            "Yêu thú thuộc ${ElementSystem.label(spawn.monster.element)} hệ; Đạo Hữu vận ${ElementSystem.label(context.playerElement)} khí."
        )
        ElementSystem.logLine(context.playerElement, spawn.monster.element)?.let { openingLog.add(it) }
        if (pets.isNotEmpty()) {
            openingLog.add("${pets.joinToString(", ") { "${it.emoji} ${it.displayName}" }} hiện thân trợ chiến!")
        }

        _uiState.update {
            it.copy(
                battleState = BattleUiState(
                    spawnId = spawn.spawnId,
                    monster = spawn.monster,
                    pets = pets,
                    playerElement = context.playerElement,
                    arMode = arMode,
                    playerHp = maxHp, playerMaxHp = maxHp,
                    playerMp = maxMp, playerMaxMp = maxMp,
                    monsterHp = monsterMaxHp, monsterMaxHp = monsterMaxHp,
                    log = openingLog
                )
            )
        }
    }

    fun useSkill(skill: BattleSkill, stats: PlayerBattleStats) {
        val battle = _uiState.value.battleState ?: return
        if (battle.outcome != null || battle.playerMp < skill.mpCost) return

        val context = _uiState.value.combatContext
        val result = BattleCalculator.resolveSkill(skill, stats, battle.monster, context)
        var newPlayerHp = battle.playerHp
        val newPlayerMp = battle.playerMp - skill.mpCost
        val log = mutableListOf<String>()

        var damageThisTurn = result.damageToMonster
        if (result.damageToMonster > 0f) {
            log.add("Đạo Hữu thi triển ${skill.displayName}${if (result.crit) " (BẠO KÍCH!)" else ""}, gây ${result.damageToMonster.toInt()} sát thương.")
            result.elementNote?.let { log.add(it) }
        }
        if (result.healToSelf > 0f) {
            newPlayerHp = (newPlayerHp + result.healToSelf).coerceAtMost(battle.playerMaxHp)
            log.add("Đạo Hữu thi triển ${skill.displayName}, hồi ${result.healToSelf.toInt()} khí huyết.")
        }

        // Linh thú đang trang bị đánh kèm, kể cả lượt người chơi dùng kỹ năng phòng thủ.
        BattleCalculator.petStrikes(battle.pets, battle.monster, stats).forEach { strike ->
            damageThisTurn += strike.damage
            val note = strike.elementNote?.let { " $it" } ?: ""
            log.add("${strike.emoji} ${strike.petName} tấn công, gây ${strike.damage.toInt()} sát thương$note.")
        }

        val newMonsterHp = (battle.monsterHp - damageThisTurn).coerceAtLeast(0f)

        if (newMonsterHp <= 0f) {
            val reward = BattleCalculator.victoryReward(battle.monster, stats)
            log.add("${battle.monster.displayName} đã bị trảm sát!")
            _uiState.update {
                it.copy(
                    battleState = battle.copy(
                        playerHp = newPlayerHp, playerMp = newPlayerMp, monsterHp = 0f,
                        log = battle.log + log, outcome = BattleOutcome.VICTORY,
                        rewardExp = reward.exp, rewardLinhThach = reward.linhThach, rewardYeuDan = reward.yeuDanWon
                    )
                )
            }
            return
        }

        // Ở AR, sát thương của yêu thú đến từ các đòn tập kích theo nhịp thời gian thật và
        // Đạo Hữu né được bằng cách quay người (xem arMonsterStrike). Nếu vẫn cộng thêm phản
        // công theo lượt ở đây thì AR khó gấp đôi mà không có gì bù lại.
        if (battle.arMode) {
            _uiState.update {
                it.copy(
                    battleState = battle.copy(
                        playerHp = newPlayerHp, playerMp = newPlayerMp, monsterHp = newMonsterHp,
                        log = battle.log + log,
                        defenseBuffActive = result.setsDefenseBuff
                    )
                )
            }
            return
        }

        val counterDmg = BattleCalculator.monsterCounterDamage(battle.monster, stats, result.setsDefenseBuff, context)
        newPlayerHp = (newPlayerHp - counterDmg).coerceAtLeast(0f)
        log.add("${battle.monster.displayName} phản công, gây ${counterDmg.toInt()} sát thương.")
        val outcome = if (newPlayerHp <= 0f) BattleOutcome.DEFEAT else null
        if (outcome == BattleOutcome.DEFEAT) log.add("Đạo Hữu kiệt sức, buộc phải triệt lui!")

        _uiState.update {
            it.copy(
                battleState = battle.copy(
                    playerHp = newPlayerHp, playerMp = newPlayerMp, monsterHp = newMonsterHp,
                    log = battle.log + log,
                    defenseBuffActive = false,
                    outcome = outcome
                )
            )
        }
    }

    /**
     * Yêu thú ra đòn trong AR mà người chơi không hề tấn công — xảy ra khi né trượt hoặc
     * đứng im quá lâu. Tách khỏi [useSkill] vì ở AR, đòn của địch có nhịp riêng theo thời
     * gian thật chứ không phải phản công theo lượt.
     */
    fun arMonsterStrike(stats: PlayerBattleStats, dodged: Boolean) {
        val battle = _uiState.value.battleState ?: return
        if (battle.outcome != null) return

        if (dodged) {
            _uiState.update {
                it.copy(
                    battleState = battle.copy(
                        log = battle.log + "Đạo Hữu xoay người tránh đòn, ${battle.monster.displayName} đánh vào chỗ trống!"
                    )
                )
            }
            return
        }

        val context = _uiState.value.combatContext
        // Hộ Thể Tụ Khí vừa thi triển thì đỡ được một nửa đòn này, rồi tan.
        val shielded = battle.defenseBuffActive
        val damage = BattleCalculator.monsterCounterDamage(battle.monster, stats, shielded, context)
        val newHp = (battle.playerHp - damage).coerceAtLeast(0f)
        val log = battle.log + if (shielded) {
            "Hộ thể chân khí đỡ bớt đòn, chỉ còn ${damage.toInt()} sát thương."
        } else {
            "${battle.monster.displayName} tập kích, gây ${damage.toInt()} sát thương."
        }
        val outcome = if (newHp <= 0f) BattleOutcome.DEFEAT else null

        _uiState.update {
            it.copy(
                battleState = battle.copy(
                    playerHp = newHp,
                    defenseBuffActive = false,
                    log = if (outcome == BattleOutcome.DEFEAT) log + "Đạo Hữu kiệt sức, buộc phải triệt lui!" else log,
                    outcome = outcome
                )
            )
        }
    }

    fun fleeBattle() {
        _uiState.update {
            it.copy(battleState = it.battleState?.copy(outcome = BattleOutcome.FLED, log = (it.battleState.log) + "Đạo Hữu triệt lui khỏi trận."))
        }
    }

    /** Gọi một lần khi outcome chuyển sang VICTORY — cộng currency (EXP do CultivationScreen tự cộng qua adminAddExp). */
    fun grantBattleRewardCurrency() {
        val battle = _uiState.value.battleState ?: return
        if (battle.outcome != BattleOutcome.VICTORY) return
        launchSafely("grantBattleRewardCurrency") {
            mapDao.addLinhThach(battle.rewardLinhThach)
            if (battle.rewardYeuDan) mapDao.addYeuDan(1)
            ensureQuestDay()
            mapDao.incrementMonstersSlain()
        }
    }

    fun dismissBattleResult() {
        val battle = _uiState.value.battleState
        if (battle?.outcome == BattleOutcome.VICTORY) {
            launchSafely("dismissBattleResult") {
                mapDao.updateSpawnStatus(battle.spawnId, SpawnStatus.CAPTURED.name)
            }
        }
        _uiState.update { it.copy(battleState = null) }
    }
}
