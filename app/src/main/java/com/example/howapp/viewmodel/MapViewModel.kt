package com.example.howapp.viewmodel

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.howapp.data.map.CurrencyType
import com.example.howapp.data.map.EncounterType
import com.example.howapp.data.map.GeocodingService
import com.example.howapp.data.map.LinhThuEntity
import com.example.howapp.data.map.LocationTrackingService
import com.example.howapp.data.map.MapDao
import com.example.howapp.data.map.MonsterCatalog
import com.example.howapp.data.map.MonsterDefinition
import com.example.howapp.data.map.PlayerCurrencyEntity
import com.example.howapp.data.map.SpawnEntity
import com.example.howapp.data.map.SpawnStatus
import com.example.howapp.data.map.StatType
import com.example.howapp.utils.BattleCalculator
import com.example.howapp.utils.LinhDiaNamer
import com.example.howapp.utils.SpawnGenerator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.osmdroid.util.GeoPoint
import kotlin.random.Random

private val DEFAULT_FALLBACK_LOCATION = GeoPoint(21.0285, 105.8542) // Hà Nội — dùng khi chưa có GPS fix
private const val SIMULATED_STEP_DEG = 0.0003 // ~30m mỗi lần bấm D-Pad

data class SpawnUiModel(
    val spawnId: String,
    val monster: MonsterDefinition,
    val lat: Double,
    val lng: Double
)

data class MapUiState(
    val hasFineLocationPermission: Boolean = false,
    val hasBackgroundLocationPermission: Boolean = false,
    val currentLocation: GeoPoint? = null,
    val mapCameraTarget: GeoPoint? = null,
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
    val searchError: String? = null
)

class MapViewModel(
    private val appContext: Context,
    private val mapDao: MapDao
) : ViewModel() {

    private val _uiState = MutableStateFlow(MapUiState())
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            mapDao.observeCaughtPets().collect { pets ->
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
            mapDao.observeActiveSpawns().collect { spawns ->
                val models = spawns.mapNotNull { spawn ->
                    MonsterCatalog.byId(spawn.monsterDefId)?.let { def ->
                        SpawnUiModel(spawn.spawnId, def, spawn.lat, spawn.lng)
                    }
                }
                _uiState.update { it.copy(nearbySpawns = models) }
            }
        }
        viewModelScope.launch {
            mapDao.observeCurrency().collect { currency ->
                _uiState.update { it.copy(currency = currency) }
            }
        }
        viewModelScope.launch { mapDao.seedCurrencyIfAbsent() }
        viewModelScope.launch {
            LocationTrackingService.currentLocation.collect { location ->
                if (!_uiState.value.simulationMode) {
                    location?.let { setEffectiveLocation(GeoPoint(it.latitude, it.longitude)) }
                }
            }
        }
        refreshPermissionState()
    }

    private fun refreshPermissionState() {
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

        _uiState.update { it.copy(hasFineLocationPermission = fineGranted, hasBackgroundLocationPermission = backgroundGranted) }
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
        _uiState.update {
            it.copy(currentLocation = point, currentRegionName = LinhDiaNamer.nameFor(point.latitude, point.longitude))
        }
        viewModelScope.launch { refreshSpawnsForLocation(point.latitude, point.longitude) }
    }

    private suspend fun refreshSpawnsForLocation(lat: Double, lng: Double) {
        val now = System.currentTimeMillis()
        val bucket = SpawnGenerator.timeBucketFor(now)
        val cell = SpawnGenerator.cellIdFor(lat, lng)
        val expiresAt = SpawnGenerator.bucketEndMillis(bucket)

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
            _uiState.update { it.copy(simulationMode = true, simulatedLocation = seed) }
            setEffectiveLocation(seed)
        } else {
            _uiState.update { it.copy(simulationMode = false, simulatedLocation = null) }
            LocationTrackingService.currentLocation.value?.let {
                setEffectiveLocation(GeoPoint(it.latitude, it.longitude))
            }
        }
    }

    fun moveSimulated(dLatSteps: Int, dLngSteps: Int) {
        if (!_uiState.value.simulationMode) return
        val current = _uiState.value.simulatedLocation ?: DEFAULT_FALLBACK_LOCATION
        val moved = GeoPoint(
            current.latitude + dLatSteps * SIMULATED_STEP_DEG,
            current.longitude + dLngSteps * SIMULATED_STEP_DEG
        )
        _uiState.update { it.copy(simulatedLocation = moved) }
        setEffectiveLocation(moved)
    }

    // --- Điều khiển bản đồ ---

    fun recenterToMe() {
        _uiState.update { it.copy(mapCameraTarget = null) }
    }

    fun searchPlace(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            val result = GeocodingService.search(query, appContext.packageName)
            if (result == null) {
                _uiState.update { it.copy(searchError = "Không tìm thấy địa danh \"$query\"") }
                return@launch
            }
            _uiState.update { it.copy(mapCameraTarget = result, searchError = null) }
            if (_uiState.value.simulationMode) {
                _uiState.update { it.copy(simulatedLocation = result) }
                setEffectiveLocation(result)
            }
        }
    }

    fun dismissSearchError() {
        _uiState.update { it.copy(searchError = null) }
    }

    // --- Linh Thú Các ---

    fun togglePetEquipped(uid: Long, equipped: Boolean) {
        viewModelScope.launch { mapDao.setPetEquipped(uid, equipped) }
    }

    // --- Thu Phục (tốn Bùa Thu Phục) ---

    fun resolveCapture(spawnId: String, perStat: Float, lukStat: Float) {
        val spawn = _uiState.value.nearbySpawns.firstOrNull { it.spawnId == spawnId } ?: return
        if ((_uiState.value.currency?.buaThuPhuc ?: 0) <= 0) return
        viewModelScope.launch {
            mapDao.addBuaThuPhuc(-1)
            val statBonus = ((perStat + lukStat) / 2f) / 100f
            val chance = (1f - spawn.monster.baseCaptureDifficulty + statBonus).coerceIn(0.05f, 0.95f)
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
            }
        }
    }

    fun dismissCaptureDialog() {
        _uiState.update { it.copy(showCaptureDialog = false, selectedSpawnId = null, captureResult = null) }
    }

    // --- Kỳ Ngộ & Linh Dược (nhặt thưởng tức thì) ---

    fun collectResourceReward(spawnId: String) {
        val spawn = _uiState.value.nearbySpawns.firstOrNull { it.spawnId == spawnId } ?: return
        viewModelScope.launch {
            when (spawn.monster.rewardCurrency) {
                CurrencyType.LINH_THACH -> mapDao.addLinhThach(spawn.monster.rewardAmount)
                CurrencyType.YEU_DAN -> mapDao.addYeuDan(spawn.monster.rewardAmount)
                CurrencyType.BUA_THU_PHUC -> mapDao.addBuaThuPhuc(spawn.monster.rewardAmount)
                null -> {}
            }
            mapDao.updateSpawnStatus(spawnId, SpawnStatus.CAPTURED.name)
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

    private fun startBattle(spawnId: String, stats: PlayerBattleStats) {
        val spawn = _uiState.value.nearbySpawns.firstOrNull { it.spawnId == spawnId } ?: return
        if (spawn.monster.type != EncounterType.YEU_THU) return
        val maxHp = BattleCalculator.battleMaxHp(stats)
        val maxMp = BattleCalculator.battleMaxMp(stats)
        val monsterMaxHp = BattleCalculator.monsterMaxHp(spawn.monster)
        _uiState.update {
            it.copy(
                battleState = BattleUiState(
                    spawnId = spawn.spawnId,
                    monster = spawn.monster,
                    playerHp = maxHp, playerMaxHp = maxHp,
                    playerMp = maxMp, playerMaxMp = maxMp,
                    monsterHp = monsterMaxHp, monsterMaxHp = monsterMaxHp,
                    log = listOf("${spawn.monster.displayName} xuất hiện, sẵn sàng giao đấu!")
                )
            )
        }
    }

    fun useSkill(skill: BattleSkill, stats: PlayerBattleStats) {
        val battle = _uiState.value.battleState ?: return
        if (battle.outcome != null || battle.playerMp < skill.mpCost) return

        val result = BattleCalculator.resolveSkill(skill, stats)
        var newPlayerHp = battle.playerHp
        val newPlayerMp = battle.playerMp - skill.mpCost
        val newMonsterHp = (battle.monsterHp - result.damageToMonster).coerceAtLeast(0f)
        val log = mutableListOf<String>()

        if (result.damageToMonster > 0f) {
            log.add("Đạo Hữu thi triển ${skill.displayName}${if (result.crit) " (BẠO KÍCH!)" else ""}, gây ${result.damageToMonster.toInt()} sát thương.")
        }
        if (result.healToSelf > 0f) {
            newPlayerHp = (newPlayerHp + result.healToSelf).coerceAtMost(battle.playerMaxHp)
            log.add("Đạo Hữu thi triển ${skill.displayName}, hồi ${result.healToSelf.toInt()} khí huyết.")
        }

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

        val counterDmg = BattleCalculator.monsterCounterDamage(battle.monster, stats, result.setsDefenseBuff)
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

    fun fleeBattle() {
        _uiState.update {
            it.copy(battleState = it.battleState?.copy(outcome = BattleOutcome.FLED, log = (it.battleState.log) + "Đạo Hữu triệt lui khỏi trận."))
        }
    }

    /** Gọi một lần khi outcome chuyển sang VICTORY — cộng currency (EXP do CultivationScreen tự cộng qua adminAddExp). */
    fun grantBattleRewardCurrency() {
        val battle = _uiState.value.battleState ?: return
        if (battle.outcome != BattleOutcome.VICTORY) return
        viewModelScope.launch {
            mapDao.addLinhThach(battle.rewardLinhThach)
            if (battle.rewardYeuDan) mapDao.addYeuDan(1)
        }
    }

    fun dismissBattleResult() {
        val battle = _uiState.value.battleState
        if (battle?.outcome == BattleOutcome.VICTORY) {
            viewModelScope.launch { mapDao.updateSpawnStatus(battle.spawnId, SpawnStatus.CAPTURED.name) }
        }
        _uiState.update { it.copy(battleState = null) }
    }
}
