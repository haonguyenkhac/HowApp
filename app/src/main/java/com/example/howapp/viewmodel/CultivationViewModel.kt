package com.example.howapp.viewmodel

import android.bluetooth.BluetoothDevice
import android.content.SharedPreferences
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.howapp.data.*
import com.example.howapp.utils.CultivationUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.LocalDateTime
import java.time.Period
import java.util.*

enum class StatPeriod { DAY, WEEK, MONTH, YEAR }

private const val WEATHER_REFRESH_INTERVAL_MS = 15 * 60 * 1000L
private val WEATHER_BUFF_TYPES = setOf(
    BuffType.THIEN_LOI_THI_LUYEN, BuffType.MEO_VU, BuffType.TUYET_LUYEN_THE, BuffType.CUONG_PHONG
)

private fun weatherBuffsFor(weather: WeatherInfo?): Set<BuffType> = when (weather?.type) {
    WeatherType.THUNDERSTORM, WeatherType.HAILSTORM -> setOf(BuffType.THIEN_LOI_THI_LUYEN)
    WeatherType.FOG -> setOf(BuffType.MEO_VU)
    WeatherType.SNOW -> setOf(BuffType.TUYET_LUYEN_THE)
    WeatherType.WINDY -> setOf(BuffType.CUONG_PHONG)
    else -> emptySet()
}

class CultivationViewModel(
    private val prefs: SharedPreferences,
    val healthManager: HealthManager,
    private val bleManager: BleManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(CultivationUiState())
    val uiState: StateFlow<CultivationUiState> = _uiState.asStateFlow()

    /**
     * Hệ số tu luyện của linh địa đang đứng. Dữ liệu này nằm ở MapViewModel, nên nhận vào dưới
     * dạng hàm cấp thay vì tham chiếu chéo hai ViewModel — CultivationScreen nối hai đầu lại.
     */
    private var linhDiaBonusProvider: () -> Float = { 1f }
    private var standingLinhDiaNameProvider: () -> String = { "" }
    private var navCueProvider: () -> com.example.howapp.data.GnaviNavigationTracker.NavUpdate? = { null }

    fun setLinhDiaBonusProvider(provider: () -> Float) {
        linhDiaBonusProvider = provider
    }

    fun setStandingLinhDiaNameProvider(provider: () -> String) {
        standingLinhDiaNameProvider = provider
    }

    private var appContext: android.content.Context? = null

    fun attachAppContext(context: android.content.Context) {
        appContext = context.applicationContext
    }

    fun setNavCueProvider(provider: () -> com.example.howapp.data.GnaviNavigationTracker.NavUpdate?) {
        navCueProvider = provider
    }

    /** Tụ Khí Đan và Phá Cảnh Đan nằm ở túi đồ (MapViewModel), nhận vào cùng kiểu như trên. */
    private var expBoostConsumer: () -> Float = { 1f }
    private var tribulationShieldConsumer: () -> Boolean = { false }

    fun setPillConsumers(expBoost: () -> Float, tribulationShield: () -> Boolean) {
        expBoostConsumer = expBoost
        tribulationShieldConsumer = tribulationShield
    }

    init {
        loadDataFromPrefs()
        setupBleListeners()
        observeIncomingWatchReports()
        consumePendingWatchReport()
        checkHealthPermissions()
        refreshEnvironmentalContext()
        startPeriodicWeatherRefresh()
    }

    private fun loadDataFromPrefs() {
        var level = prefs.getInt("CURRENT_LEVEL", 0)
        val totalExp = prefs.getFloat("TOTAL_EXP", 0f)
        
        // MIGRATION: Nếu là người chơi cũ chưa có CURRENT_LEVEL, tính toán từ EXP
        if (level == 0) {
            level = if (totalExp < 1f) 1 else (kotlin.math.sqrt(totalExp.toDouble())).toInt().coerceAtLeast(1)
            prefs.edit().putInt("CURRENT_LEVEL", level).apply()
        }

        _uiState.value = _uiState.value.copy(
            level = level,
            totalExp = totalExp,
            expGoal = (level * level * 100f).coerceAtLeast(100f),
            userName = prefs.getString("USER_NAME", "Đạo Hữu") ?: "Đạo Hữu",
            
            statSTR = prefs.getFloat("STAT_STR", 10f),
            statDEX = prefs.getFloat("STAT_DEX", 10f),
            statCON = prefs.getFloat("STAT_CON", 10f),
            statINT = prefs.getFloat("STAT_INT", 10f),
            statWIS = prefs.getFloat("STAT_WIS", 10f),
            statWIL = prefs.getFloat("STAT_WIL", 10f),
            statCHA = prefs.getFloat("STAT_CHA", 10f),
            statLUK = prefs.getFloat("STAT_LUK", 10f),
            statPER = prefs.getFloat("STAT_PER", 10f),
            statRES = prefs.getFloat("STAT_RES", 10f),
            
            accumulatedQi = QiType.entries.associateWith { 
                prefs.getFloat("ACCUMULATED_QI_${it.name}", 0f)
            },
            
            yinEnergy = prefs.getFloat("YIN_ENERGY", 0f),
            yangEnergy = prefs.getFloat("YANG_ENERGY", 0f),
            
            steps = prefs.getInt("REAL_STEPS", 0),
            heartRate = prefs.getInt("REAL_HR", 0),
            calories = prefs.getFloat("REAL_CALORIES", 0f),
            spo2 = prefs.getInt("REAL_SPO2", 0),
            distance = prefs.getFloat("REAL_DISTANCE", 0f).toDouble(),
            elevation = prefs.getFloat("REAL_ELEVATION", 0f).toDouble(),
            sleepMinutes = prefs.getInt("REAL_SLEEP", 0),
            activeMinutes = prefs.getInt("REAL_ACTIVE_MINUTES", 0),
            stressLevel = prefs.getInt("REAL_STRESS", 0),
            vitality = prefs.getInt("REAL_VITALITY", 0),
            heartRateMax = prefs.getInt("REAL_HR_MAX", 0),
            heartRateMin = prefs.getInt("REAL_HR_MIN", 0),
            syncMode = prefs.getInt("SYNC_MODE", 0),
            avatarUri = prefs.getString("USER_AVATAR", "") ?: "",
            bleAuthKey = prefs.getString("BLE_AUTH_KEY", "") ?: "",
            selectedBleDeviceAddress = prefs.getString("BLE_DEVICE_ADDR", "") ?: "",
            watchAlertsEnabled = prefs.getBoolean(com.example.howapp.data.WatchSyncProtocol.PREF_ALERTS_ENABLED, true),
            watchLastSyncMs = prefs.getLong(com.example.howapp.data.WatchSyncProtocol.PREF_LAST_SYNC_MS, 0L),
            watchLastExportJson = prefs.getString(com.example.howapp.data.WatchSyncProtocol.PREF_LAST_EXPORT_JSON, "") ?: "",
            watchBridgeToken = com.example.howapp.data.WatchSyncProtocol.getOrCreateBridgeToken(prefs),
            gnaviBandName = prefs.getString(com.example.howapp.data.WatchSyncProtocol.PREF_GNAVI_BAND_NAME, "") ?: "",
            gnaviBandAddress = prefs.getString(com.example.howapp.data.WatchSyncProtocol.PREF_GNAVI_BAND_ADDR, "") ?: "",
            gnaviBridgeEnabled = prefs.getBoolean(com.example.howapp.data.WatchSyncProtocol.PREF_GNAVI_ENABLED, true),
            gnaviLogFileName = prefs.getString("GNAVI_LOG_FILE_NAME", "") ?: "",
            dailyStreakDays = com.example.howapp.utils.DailyStreakHelper.evaluate(
                previousStreak = prefs.getInt("STREAK_COUNT", 0),
                lastQualifiedDate = prefs.getString("STREAK_LAST_DATE", "") ?: "",
                todayDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()),
                stepsToday = prefs.getInt("REAL_STEPS", 0),
                sleepMinutesToday = prefs.getInt("REAL_SLEEP", 0)
            ).streakDays,
            dailyGoalMetToday = com.example.howapp.utils.DailyStreakHelper.evaluate(
                previousStreak = prefs.getInt("STREAK_COUNT", 0),
                lastQualifiedDate = prefs.getString("STREAK_LAST_DATE", "") ?: "",
                todayDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()),
                stepsToday = prefs.getInt("REAL_STEPS", 0),
                sleepMinutesToday = prefs.getInt("REAL_SLEEP", 0)
            ).goalMetToday
        )
        refreshBondedWearables()
        updateCultivationPath()
        refreshDominantQi()
    }

    /**
     * Ngũ hành bản thân = loại linh khí tích lũy được nhiều nhất, tức là kết quả của thói quen
     * sinh hoạt và thời tiết nơi Đạo Hữu sống. Quyết định tương sinh tương khắc khi giao đấu
     * (xem ElementSystem), nên phải cập nhật lại mỗi khi kho linh khí thay đổi.
     */
    private fun refreshDominantQi() {
        val dominant = _uiState.value.accumulatedQi
            .filterValues { it > 0f }
            .maxByOrNull { it.value }
            ?.key ?: QiType.EARTH
        if (dominant != _uiState.value.dominantQi) {
            _uiState.value = _uiState.value.copy(dominantQi = dominant)
        }
    }

    private fun refreshEnvironmentalContext() {
        viewModelScope.launch {
            try {
                val weather = healthManager.fetchCurrentWeather()
                _uiState.update { it.copy(currentWeather = weather) }
                refreshWeatherBuffs()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("CultivationViewModel", "refreshEnvironmentalContext failed: ${e.message}")
            }
        }
    }

    /** Tự cảm ứng lại thiên địa (thời tiết) định kỳ trong lúc app đang mở, không cần chờ đồng bộ sức khỏe. */
    private fun startPeriodicWeatherRefresh() {
        viewModelScope.launch {
            while (true) {
                delay(WEATHER_REFRESH_INTERVAL_MS)
                refreshEnvironmentalContext()
            }
        }
    }

    /** Cập nhật các buff do thời tiết mang lại mà không ảnh hưởng buff liên quan sức khỏe đã có. */
    private fun refreshWeatherBuffs() {
        val current = _uiState.value
        val nonWeatherBuffs = current.activeBuffs - WEATHER_BUFF_TYPES
        _uiState.value = current.copy(activeBuffs = nonWeatherBuffs + weatherBuffsFor(current.currentWeather))
    }

    private fun updateCultivationPath() {
        val s = _uiState.value
        val yin = s.yinEnergy
        val yang = s.yangEnergy
        val total = yin + yang
        if (total == 0f) return

        val diff = Math.abs(yin - yang)
        val balance = diff / total
        
        val newPath = when {
            // Song Tu (Song Tu - Primordial Chaos): Cả 2 đều cao và cân bằng
            yin > 500 && yang > 500 && balance < 0.1f -> CultivationPath.CHAOS
            
            // Ma Đạo (Demonic): Lệch pha nặng hoặc Stress quá cao/Mất ngủ nặng
            balance > 0.5f || s.stressLevel > 70 || s.sleepMinutes < 240 -> CultivationPath.DEMONIC
            
            // Tiên Đạo (Orthodox): Cân bằng và tâm cảnh bình ổn
            balance < 0.2f && s.stressLevel < 40 -> CultivationPath.ORTHODOX
            
            // Mặc định dựa trên năng lượng chủ đạo
            else -> if (yin > yang) CultivationPath.DEMONIC else CultivationPath.ORTHODOX
        }
        _uiState.value = _uiState.value.copy(currentPath = newPath)
    }

    private fun setupBleListeners() {
        val discoveredDevices = mutableSetOf<BluetoothDevice>()
        val discoveredLock = Any()
        bleManager.onDeviceDiscovered = { device ->
            val snapshot = synchronized(discoveredLock) {
                if (!discoveredDevices.add(device)) null
                else discoveredDevices.toList()
            }
            if (snapshot != null) {
                _uiState.update { it.copy(discoveredDevices = snapshot) }
            }
        }
        bleManager.onConnectionStateChanged = { state ->
            _uiState.update { it.copy(connectionState = state) }
        }
        bleManager.onAuthSent = { status ->
            _uiState.update { it.copy(connectionState = status) }
        }
        viewModelScope.launch {
            bleManager.bleLogs.collect { logs ->
                _uiState.update { it.copy(bleLogs = logs) }
            }
        }
        viewModelScope.launch {
            bleManager.linkState.collect { link ->
                val enc = link is com.example.howapp.data.BleAuthHandshake.LinkState.Authenticated && link.encrypted
                _uiState.update { it.copy(isBleEncrypted = enc) }
            }
        }
    }

    fun clearBleLogs() {
        bleManager.clearBleLogs()
    }

    fun exportBleLogsText(): String = bleManager.exportBleLogsText()

    private var lastBleNavKey: String? = null

    fun pushNavigationOverBleIfReady(nav: com.example.howapp.data.GnaviNavigationTracker.NavUpdate?) {
        if (nav == null) {
            lastBleNavKey = null
            return
        }
        if (!_uiState.value.gnaviBridgeEnabled || !bleManager.isEncryptedSessionReady()) return
        val key = "${nav.targetId}|${nav.arrow}|${nav.distanceMeters / 5}|${nav.milestone.name}"
        if (key == lastBleNavKey) return
        if (bleManager.sendNavigationCueOverBle(nav)) {
            lastBleNavKey = key
        }
    }

    fun sendExperimentalRpkViaBle(context: android.content.Context) {
        viewModelScope.launch {
            val bytes = runCatching {
                context.assets.open("howapp_miband9.rpk").use { it.readBytes() }
            }.getOrNull()
            if (bytes == null || bytes.isEmpty()) {
                _uiState.update { it.copy(rpkBleTransferStatus = "Không đọc được file howapp_miband9.rpk trong app.") }
                return@launch
            }
            var lastChunks = 0
            var totalChunks = 0
            val ok = bleManager.sendExperimentalRpkTransfer("howapp_miband9.rpk", bytes) { sent, total ->
                lastChunks = sent
                totalChunks = total
            }
            val msg = if (ok) {
                "Đã xếp hàng $lastChunks/$totalChunks mảnh Protobuf (${bytes.size / 1024} KB). Xem nhật ký BLE để đối chiếu phản hồi vòng."
            } else {
                val state = _uiState.value
                val targetMac = state.selectedBleDeviceAddress.ifBlank { state.gnaviBandAddress }
                val hints = buildList {
                    if (targetMac.isBlank()) add("chưa chọn địa chỉ MAC vòng tay")
                    if (state.bleAuthKey.isBlank()) add("chưa nhập Auth Key")
                }
                val reason = if (hints.isNotEmpty()) {
                    hints.joinToString(", ")
                } else {
                    "trạng thái BLE: ${state.connectionState}"
                }
                "Chưa gửi được ($reason). Mở mục 'Khóa BLE / Auth Key (Nâng cao)' phía trên và bấm 'Kết nối BLE' trước khi thử nạp .rpk."
            }
            _uiState.update { it.copy(rpkBleTransferStatus = msg) }
        }
    }

    fun triggerSync() {
        if ((_uiState.value.syncMode == 0 || _uiState.value.syncMode == 2) && !_uiState.value.isSyncing) {
            syncHealthConnectData()
        }
    }

    private fun syncHealthConnectData() {
        if (_uiState.value.isSyncing) return
        _uiState.update { it.copy(isSyncing = true) }
        viewModelScope.launch {
            try {
                val result = healthManager.fetchHealthData()
                val hourlySteps = healthManager.fetchHourlySteps()
                val hourlySPO2 = healthManager.fetchHourlySPO2()
                val hourlyStress = healthManager.fetchHourlyStress()

                if (result != null) {
                    _uiState.update {
                        it.copy(
                            hourlySteps = hourlySteps,
                            hourlySPO2 = hourlySPO2,
                            hourlyStress = hourlyStress
                        )
                    }
                    processRpgCultivationWithHistory(hourlySteps, result)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("CultivationViewModel", "syncHealthConnectData failed: ${e.message}")
            } finally {
                _uiState.update { it.copy(isSyncing = false) }
            }
        }
    }

    fun dismissSyncMessage() {
        _uiState.value = _uiState.value.copy(syncMessage = null)
    }

    private fun processRpgCultivationWithHistory(
        hourlySteps: List<com.example.howapp.data.HourlyStepsData>,
        summary: com.example.howapp.data.HealthDataResult
    ) {
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val lastSyncDate = prefs.getString("LAST_SYNC_DATE", "")
        val isNewDay = todayStr != lastSyncDate
        
        val editor = prefs.edit()
        val hourlyDeltaMap = mutableMapOf<Int, Int>()
        var totalAddedSteps = 0
        
        hourlySteps.forEach { data ->
            val key = "HOURLY_STEPS_${data.hour}"
            val oldHourSteps = if (isNewDay) 0 else prefs.getInt(key, 0)
            val delta = (data.steps - oldHourSteps).coerceAtLeast(0)
            if (delta > 0) {
                hourlyDeltaMap[data.hour] = delta
                totalAddedSteps += delta
                editor.putInt(key, data.steps)
            }
        }

        if (totalAddedSteps == 0 && !isNewDay) {
            _uiState.value = _uiState.value.copy(syncMessage = "Thiên địa bình lặng, chưa có linh khí mới để luyện hóa.")
            updateInstantStats(summary, todayStr)
            return
        }

        var addedSTR = 0f
        var addedDEX = 0f
        var addedINT = 0f
        var addedCON = 0f
        var addedWIS = 0f
        var addedWIL = 0f
        var addedCHA = 0f
        var addedPER = 0f
        var addedRES = 0f
        var addedLUK = 0f
        
        var addedYin = 0f
        var addedYang = 0f
        val absorbedQi = mutableMapOf<QiType, Float>()

        // Tác động riêng của từng dạng thời tiết lên tu luyện (xem WeatherType)
        val weatherStatBonus = mutableMapOf<StatKey, Float>()
        var weightedWeatherExpMult = 0f

        hourlyDeltaMap.forEach { (hour, delta) ->
            val historicalWeather = healthManager.getWeatherForHour(hour)
            val qi = CultivationUtils.determineQiType(historicalWeather)
            val amount = delta * 0.001f

            absorbedQi[qi] = (absorbedQi[qi] ?: 0f) + amount
            if (CultivationUtils.isYang(hour)) addedYang += amount else addedYin += amount

            val weatherType = historicalWeather.type
            weightedWeatherExpMult += delta * weatherType.expMultiplier
            weatherType.bonusStat?.let { key ->
                weatherStatBonus[key] = (weatherStatBonus[key] ?: 0f) + amount * weatherType.bonusAmount
            }
            weatherType.penaltyStat?.let { key ->
                weatherStatBonus[key] = (weatherStatBonus[key] ?: 0f) - amount * weatherType.penaltyAmount
            }

            when (qi) {
                QiType.WOOD -> { 
                    addedDEX += amount * 0.5f 
                    addedCHA += amount * 0.2f 
                }
                QiType.FIRE -> { 
                    addedSTR += amount * 0.8f 
                    addedPER += amount * 0.4f 
                }
                QiType.WATER -> { 
                    addedCON += amount * 0.6f 
                    addedRES += amount * 0.3f 
                }
                QiType.METAL -> { 
                    addedINT += amount * 0.5f 
                    addedWIL += amount * 0.3f 
                }
                QiType.EARTH -> { 
                    addedWIS += amount * 0.4f 
                    addedLUK += amount * 0.1f
                    addedCON += amount * 0.2f 
                }
                else -> {}
            }
        }

        // Logic giấc ngủ & Tĩnh dưỡng (Master Design 2.2)
        val oldSleep = if (isNewDay) 0 else prefs.getInt("REAL_SLEEP", 0)
        val addedSleep = (summary.sleepDurationMinutes - oldSleep).coerceAtLeast(0)
        if (addedSleep > 0) {
            addedCON += addedSleep * 0.005f  // Deep Sleep bồi bổ Căn Cơ
            addedINT += addedSleep * 0.003f  // REM Sleep bồi bổ Thần Thức
            addedWIS += addedSleep * 0.002f  // Sleep Duration tăng Ngộ Tính
            absorbedQi[QiType.WATER] = (absorbedQi[QiType.WATER] ?: 0f) + addedSleep * 0.01f
        }

        if (totalAddedSteps > 0) {
            if (summary.activeMinutes > 0) addedCHA += summary.activeMinutes * 0.01f
            if (summary.heartRateMax > 120) addedPER += (summary.heartRateMax - 120) * 0.005f
            if (summary.heartRateMin in 40..65) addedRES += 0.1f
        }
        
        // Đạo tâm tăng khi Stress thấp (Master Design 2.5)
        if (summary.stressLevel < 30 && summary.stressLevel > 0) addedWIL += 0.05f
        
        // Huyết mạch SpO2 bồi đắp Căn Cơ và Kháng Tính (Master Design 2.4)
        if (summary.spo2 > 95) {
            addedCON += 0.02f
            addedRES += 0.01f
        }

        // Phúc duyên (LUK) - Tăng khi có sự cân bằng hoặc đạt mốc đặc biệt
        if (addedYin > 0 && addedYang > 0 && Math.abs(addedYin - addedYang) < 0.5f) addedLUK += 0.1f

        var expMultiplier = 1.0f
        if (_uiState.value.currentPath == CultivationPath.DEMONIC) {
            expMultiplier = 3.0f // Ma Đạo tăng cấp nhanh (Master Design)
        }
        // Thời tiết thuận lợi (VD: Giông Sét, Tuyết) đẩy nhanh tu vi; thời tiết u ám làm chậm lại
        val avgWeatherExpMultiplier = if (totalAddedSteps > 0) weightedWeatherExpMult / totalAddedSteps else 1f
        expMultiplier *= avgWeatherExpMultiplier

        // Đứng trong linh địa (chùa, trường học, công viên...) thì tu luyện nhanh hơn. Đây là
        // thứ khiến việc đi tới một *địa điểm cụ thể* có giá trị, chứ không chỉ đi cho đủ bước.
        expMultiplier *= linhDiaBonusProvider()

        // Tụ Khí Đan nếu đã uống — hàm này tự tiêu dược lực khi trả về hệ số.
        expMultiplier *= expBoostConsumer()

        val newTotalExp = _uiState.value.totalExp + (totalAddedSteps * 0.1f * expMultiplier)
        
        // Cộng dồn linh khí vào kho lưu trữ
        val currentAccQi = _uiState.value.accumulatedQi.toMutableMap()
        absorbedQi.forEach { (type, amount) ->
            currentAccQi[type] = (currentAccQi[type] ?: 0f) + amount
        }

        updateVitalityStats(summary)
        updateActiveBuffs(summary)

        val s = _uiState.value
        _uiState.value = s.copy(
            statSTR = s.statSTR + addedSTR + (weatherStatBonus[StatKey.STR] ?: 0f),
            statDEX = s.statDEX + addedDEX + (weatherStatBonus[StatKey.DEX] ?: 0f),
            statINT = s.statINT + addedINT + (weatherStatBonus[StatKey.INT] ?: 0f),
            statCON = s.statCON + addedCON + (weatherStatBonus[StatKey.CON] ?: 0f),
            statWIS = s.statWIS + addedWIS + (weatherStatBonus[StatKey.WIS] ?: 0f),
            statWIL = s.statWIL + addedWIL + (weatherStatBonus[StatKey.WIL] ?: 0f),
            statCHA = s.statCHA + addedCHA + (weatherStatBonus[StatKey.CHA] ?: 0f),
            statPER = s.statPER + addedPER + (weatherStatBonus[StatKey.PER] ?: 0f),
            statRES = s.statRES + addedRES + (weatherStatBonus[StatKey.RES] ?: 0f),
            statLUK = s.statLUK + addedLUK + (weatherStatBonus[StatKey.LUK] ?: 0f),
            yinEnergy = s.yinEnergy + addedYin,
            yangEnergy = s.yangEnergy + addedYang,
            totalExp = newTotalExp,
            accumulatedQi = currentAccQi,
            lastCultivationReport = absorbedQi,
            showCultivationReport = absorbedQi.isNotEmpty(),
            steps = summary.steps,
            heartRate = summary.heartRate,
            calories = summary.calories,
            spo2 = summary.spo2,
            sleepMinutes = summary.sleepDurationMinutes,
            stressLevel = summary.stressLevel,
            heartRateMax = summary.heartRateMax,
            heartRateMin = summary.heartRateMin,
            heartRateHistory = summary.heartRateHistory,
            sleepStages = summary.sleepStages
        )
        refreshDominantQi()

        // Lưu linh khí nhận được hôm nay vào lịch sử (Master Design 3.1)
        absorbedQi.forEach { (type, amount) ->
            val key = "DAILY_QI_${todayStr}_${type.name}"
            val current = prefs.getFloat(key, 0f)
            editor.putFloat(key, current + amount)
        }

        editor.putString("LAST_SYNC_DATE", todayStr).apply()
        updateCultivationPath()
        saveAllDataToPrefs()
    }

    private fun updateVitalityStats(summary: com.example.howapp.data.HealthDataResult) {
        val s = _uiState.value
        val maxHp = s.statCON * 100 + s.level * 200
        val currentHp = maxHp * (summary.spo2 / 100f).coerceIn(0f, 1f)
        
        val maxMp = s.statINT * 100 + s.level * 50
        val currentMp = maxMp * (summary.sleepDurationMinutes / 480f).coerceIn(0f, 1f)
        
        val currentSp = (100 - summary.stressLevel).coerceIn(0, 100)
        
        _uiState.value = _uiState.value.copy(
            maxHp = maxHp,
            currentHp = currentHp,
            maxMp = maxMp,
            currentMp = currentMp,
            currentSp = currentSp
        )
    }

    private fun updateActiveBuffs(summary: com.example.howapp.data.HealthDataResult) {
        val buffs = mutableSetOf<com.example.howapp.data.BuffType>()

        if (summary.sleepDurationMinutes > 420) buffs.add(com.example.howapp.data.BuffType.LINH_THAN)
        if (summary.activeMinutes > 30) buffs.add(com.example.howapp.data.BuffType.CHIEN_Y)
        if (summary.steps > 8000) buffs.add(com.example.howapp.data.BuffType.LINH_KHI_DOI_DAO)
        if (summary.stressLevel in 1..29) buffs.add(com.example.howapp.data.BuffType.TAM_NHU)
        if (summary.stressLevel > 70 || summary.sleepDurationMinutes < 240) buffs.add(com.example.howapp.data.BuffType.TAM_MA)

        _uiState.value = _uiState.value.copy(activeBuffs = buffs + weatherBuffsFor(_uiState.value.currentWeather))
    }

    // --- Admin Tools ---
    fun adminAddExp(amount: Float) {
        val newExp = _uiState.value.totalExp + amount
        _uiState.value = _uiState.value.copy(totalExp = newExp)
        if (newExp >= _uiState.value.expGoal) {
            _uiState.value = _uiState.value.copy(showBreakthrough = true)
        }
        saveAllDataToPrefs()
    }

    fun adminSetStat(stat: String, value: Float) {
        val s = _uiState.value
        _uiState.value = when(stat) {
            "STR" -> s.copy(statSTR = value)
            "DEX" -> s.copy(statDEX = value)
            "CON" -> s.copy(statCON = value)
            "INT" -> s.copy(statINT = value)
            "WIS" -> s.copy(statWIS = value)
            "WIL" -> s.copy(statWIL = value)
            "LUK" -> s.copy(statLUK = value)
            "PER" -> s.copy(statPER = value)
            "RES" -> s.copy(statRES = value)
            "CHA" -> s.copy(statCHA = value)
            else -> s
        }
        saveAllDataToPrefs()
    }

    fun adminForceTribulation() {
        _uiState.value = _uiState.value.copy(showTribulation = true, tribulationSuccess = null)
    }

    fun adminSetPath(path: com.example.howapp.data.CultivationPath) {
        _uiState.value = _uiState.value.copy(currentPath = path)
        saveAllDataToPrefs()
    }

    fun adminToggleBuff(buff: com.example.howapp.data.BuffType) {
        val current = _uiState.value.activeBuffs.toMutableSet()
        if (current.contains(buff)) current.remove(buff) else current.add(buff)
        _uiState.value = _uiState.value.copy(activeBuffs = current)
    }

    private fun updateInstantStats(summary: com.example.howapp.data.HealthDataResult, todayStr: String) {
        val streak = com.example.howapp.utils.DailyStreakHelper.evaluate(
            previousStreak = prefs.getInt("STREAK_COUNT", 0),
            lastQualifiedDate = prefs.getString("STREAK_LAST_DATE", "") ?: "",
            todayDate = todayStr,
            stepsToday = summary.steps,
            sleepMinutesToday = summary.sleepDurationMinutes
        )
        _uiState.value = _uiState.value.copy(
            steps = summary.steps,
            heartRate = summary.heartRate,
            calories = summary.calories,
            spo2 = summary.spo2,
            sleepMinutes = summary.sleepDurationMinutes,
            stressLevel = summary.stressLevel,
            heartRateMax = summary.heartRateMax,
            heartRateMin = summary.heartRateMin,
            heartRateHistory = summary.heartRateHistory,
            sleepStages = summary.sleepStages,
            dailyStreakDays = streak.streakDays,
            dailyGoalMetToday = streak.goalMetToday
        )
        prefs.edit()
            .putString("LAST_SYNC_DATE", todayStr)
            .putInt("STREAK_COUNT", streak.streakDays)
            .putString("STREAK_LAST_DATE", streak.lastQualifiedDate)
            .apply()
        saveAllDataToPrefs()
    }

    private fun saveAllDataToPrefs() {
        val s = _uiState.value
        prefs.edit().apply {
            putFloat("STAT_STR", s.statSTR)
            putFloat("STAT_DEX", s.statDEX)
            putFloat("STAT_CON", s.statCON)
            putFloat("STAT_INT", s.statINT)
            putFloat("STAT_WIS", s.statWIS)
            putFloat("STAT_WIL", s.statWIL)
            putFloat("STAT_CHA", s.statCHA)
            putFloat("STAT_LUK", s.statLUK)
            putFloat("STAT_PER", s.statPER)
            putFloat("STAT_RES", s.statRES)
            putFloat("YIN_ENERGY", s.yinEnergy)
            putFloat("YANG_ENERGY", s.yangEnergy)
            putFloat("TOTAL_EXP", s.totalExp)
            putInt("CURRENT_LEVEL", s.level)
            putInt("REAL_STEPS", s.steps)
            putInt("REAL_HR", s.heartRate)
            putFloat("REAL_CALORIES", s.calories)
            putInt("REAL_SPO2", s.spo2)
            putInt("REAL_SLEEP", s.sleepMinutes)
            putInt("REAL_STRESS", s.stressLevel)
            putInt("REAL_HR_MAX", s.heartRateMax)
            putInt("REAL_HR_MIN", s.heartRateMin)
            s.accumulatedQi.forEach { (type, amount) ->
                putFloat("ACCUMULATED_QI_${type.name}", amount)
            }
        }.apply()
    }

    fun startBleScan() {
        bleManager.startScan { scanning ->
            _uiState.value = _uiState.value.copy(isScanning = scanning)
        }
    }

    fun connectToBleDevice(device: BluetoothDevice) {
        bleManager.connectToDevice(device, _uiState.value.bleAuthKey)
    }

    fun updateBleAuthKey(key: String) {
        prefs.edit().putString("BLE_AUTH_KEY", key).apply()
        _uiState.value = _uiState.value.copy(bleAuthKey = key)
    }

    fun updateSyncMode(mode: Int) {
        prefs.edit().putInt("SYNC_MODE", mode).apply()
        _uiState.value = _uiState.value.copy(syncMode = mode)
    }

    fun setWatchAlertsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(com.example.howapp.data.WatchSyncProtocol.PREF_ALERTS_ENABLED, enabled).apply()
        _uiState.value = _uiState.value.copy(watchAlertsEnabled = enabled)
    }

    fun regenerateWatchBridgeToken() {
        val newToken = com.example.howapp.data.WatchSyncProtocol.regenerateBridgeToken(prefs)
        _uiState.value = _uiState.value.copy(
            watchBridgeToken = newToken,
            watchSyncStatus = "Đã tạo mã cầu nối mới. Cập nhật lại trong cầu nối của bạn."
        )
    }

    fun refreshBondedWearables() {
        val list = bleManager.getBondedWearableDevices().map { device ->
            val name = runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Thiết bị Bluetooth"
            val address = runCatching { device.address }.getOrNull().orEmpty()
            BondedWearableInfo(name = name, address = address)
        }.filter { it.address.isNotBlank() }

        val current = _uiState.value
        val autoBand = if (current.gnaviBandAddress.isBlank()) {
            list.firstOrNull {
                it.name.contains("Band", ignoreCase = true) ||
                    it.name.contains("Xiaomi", ignoreCase = true) ||
                    it.name.contains("Watch", ignoreCase = true)
            }
        } else null

        if (autoBand != null) {
            prefs.edit()
                .putString(com.example.howapp.data.WatchSyncProtocol.PREF_GNAVI_BAND_NAME, autoBand.name)
                .putString(com.example.howapp.data.WatchSyncProtocol.PREF_GNAVI_BAND_ADDR, autoBand.address)
                .apply()
        }

        val resolvedAddr = autoBand?.address ?: current.gnaviBandAddress
        val systemConnected = resolvedAddr.isNotBlank() && bleManager.isDeviceGattConnectedInSystem(resolvedAddr)
        val updatedConnState = if (systemConnected && current.connectionState == "Chưa kết nối") {
            "Đang kết nối trên máy qua Mi Fitness (Bluetooth ✓)"
        } else {
            current.connectionState
        }

        _uiState.value = current.copy(
            bondedWearables = list,
            hasBluetoothConnectPerm = bleManager.hasBluetoothConnectPermission(),
            isBluetoothEnabled = bleManager.isBluetoothEnabled(),
            gnaviBandName = autoBand?.name ?: current.gnaviBandName,
            gnaviBandAddress = resolvedAddr,
            connectionState = updatedConnState
        )
    }

    fun selectGnaviBand(name: String, address: String) {
        prefs.edit()
            .putString(com.example.howapp.data.WatchSyncProtocol.PREF_GNAVI_BAND_NAME, name)
            .putString(com.example.howapp.data.WatchSyncProtocol.PREF_GNAVI_BAND_ADDR, address)
            .putBoolean(com.example.howapp.data.WatchSyncProtocol.PREF_GNAVI_ENABLED, true)
            .apply()
        _uiState.value = _uiState.value.copy(
            gnaviBandName = name,
            gnaviBandAddress = address,
            gnaviBridgeEnabled = true,
            watchSyncStatus = "Đã gắn kết nối Gnavi với $name."
        )
    }

    fun setGnaviBridgeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(com.example.howapp.data.WatchSyncProtocol.PREF_GNAVI_ENABLED, enabled).apply()
        _uiState.value = _uiState.value.copy(gnaviBridgeEnabled = enabled)
    }

    fun importMiFitnessLog(context: android.content.Context, uri: android.net.Uri) {
        if (_uiState.value.isImportingGnaviLog) return
        _uiState.update { it.copy(isImportingGnaviLog = true, gnaviLogImportStatus = "Đang phân tích tệp nhật ký Mi Fitness...") }
        val appCtx = context.applicationContext
        viewModelScope.launch {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.example.howapp.data.MiFitnessLogParser.parseFromUri(appCtx, uri)
            }
            when (result) {
                is com.example.howapp.data.MiFitnessLogParser.ParseResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isImportingGnaviLog = false,
                            gnaviLogImportStatus = result.message
                        )
                    }
                }
                is com.example.howapp.data.MiFitnessLogParser.ParseResult.Success -> {
                    val info = result.info
                    val current = _uiState.value
                    val resolvedKey = info.authKey ?: current.bleAuthKey
                    val resolvedMac = info.macAddress ?: current.gnaviBandAddress.ifBlank { current.selectedBleDeviceAddress }
                    val resolvedName = info.deviceName.ifBlank { current.gnaviBandName.ifBlank { "Xiaomi Smart Band 9" } }

                    prefs.edit().apply {
                        if (resolvedKey.isNotBlank()) putString("BLE_AUTH_KEY", resolvedKey)
                        if (resolvedMac.isNotBlank()) {
                            putString("BLE_DEVICE_ADDR", resolvedMac)
                            putString(com.example.howapp.data.WatchSyncProtocol.PREF_GNAVI_BAND_ADDR, resolvedMac)
                        }
                        putString(com.example.howapp.data.WatchSyncProtocol.PREF_GNAVI_BAND_NAME, resolvedName)
                        putString("GNAVI_LOG_FILE_NAME", info.pickedFileName)
                        putBoolean(com.example.howapp.data.WatchSyncProtocol.PREF_GNAVI_ENABLED, true)
                    }.apply()

                    val summaryParts = buildList {
                        add("Thiết bị: $resolvedName")
                        if (!info.macAddress.isNullOrBlank()) add("MAC ${info.macAddress}")
                        if (!info.authKey.isNullOrBlank()) add("Auth Key ✓")
                    }
                    _uiState.update {
                        it.copy(
                            isImportingGnaviLog = false,
                            bleAuthKey = resolvedKey,
                            selectedBleDeviceAddress = resolvedMac,
                            gnaviBandName = resolvedName,
                            gnaviBandAddress = resolvedMac,
                            gnaviBridgeEnabled = true,
                            gnaviLogFileName = info.pickedFileName,
                            gnaviLogImportStatus = "Đã nhập từ ${info.pickedFileName} (${summaryParts.joinToString(" • ")})."
                        )
                    }

                    if (resolvedMac.isNotBlank() && resolvedKey.isNotBlank() && bleManager.hasBluetoothConnectPermission() && bleManager.isBluetoothEnabled()) {
                        bleManager.connectByAddress(resolvedMac, resolvedKey)
                    }
                }
            }
        }
    }

    fun connectGnaviBleDirect() {
        val s = _uiState.value
        val mac = s.gnaviBandAddress.ifBlank { s.selectedBleDeviceAddress }
        if (mac.isBlank() || s.bleAuthKey.isBlank()) {
            _uiState.update {
                it.copy(gnaviLogImportStatus = "Cần đủ địa chỉ MAC và Auth Key (hãy nhập tệp nhật ký Mi Fitness).")
            }
            return
        }
        bleManager.connectByAddress(mac, s.bleAuthKey)
    }

    private var lastWatchPayloadSignature: String? = null
    private var lastWatchAutoPushMs: Long = 0L

    fun buildAndPushWatchSnapshot(context: android.content.Context, force: Boolean = true): String {
        val s = _uiState.value
        val pathMult = if (s.currentPath == CultivationPath.DEMONIC) 3.0f else 1.0f
        val weatherMult = s.currentWeather?.type?.expMultiplier ?: 1.0f
        val linhDiaMult = runCatching { linhDiaBonusProvider() }.getOrDefault(1.0f)
        val totalMult = pathMult * weatherMult * linhDiaMult
        val nav = runCatching { navCueProvider() }.getOrNull()
        val now = System.currentTimeMillis()
        val snapshot = com.example.howapp.data.WatchSyncProtocol.WatchSnapshot(
            userName = s.userName,
            level = s.level,
            realm = com.example.howapp.utils.RealmSystem.getFullRealmName(s.level),
            totalExp = s.totalExp,
            expGoal = s.expGoal,
            path = s.currentPath.name,
            dominantQi = s.dominantQi.name,
            expMultiplier = totalMult,
            hp = s.currentHp.toInt(),
            maxHp = s.maxHp.toInt(),
            mp = s.currentMp.toInt(),
            maxMp = s.maxMp.toInt(),
            steps = s.steps,
            heartRate = s.heartRate,
            spo2 = s.spo2,
            standingLinhDia = runCatching { standingLinhDiaNameProvider() }.getOrDefault(""),
            weatherName = s.currentWeather?.type?.label ?: "Bình Lặng",
            breakthroughReady = s.showBreakthrough || s.totalExp >= s.expGoal,
            navTarget = nav?.let { "${it.targetEmoji} ${it.targetName}" } ?: "",
            navArrow = nav?.arrow ?: "",
            navDistanceMeters = nav?.distanceMeters ?: 0,
            navHint = nav?.directionLabel ?: "",
            navEtaMinutes = nav?.etaMinutes ?: 0,
            navMilestone = nav?.milestone?.name ?: "",
            timestamp = now
        )
        val signature = snapshot.contentSignature()
        val urgent = force || snapshot.breakthroughReady || nav?.milestone == com.example.howapp.data.GnaviNavigationTracker.MilestoneTier.ARRIVED
        if (!com.example.howapp.data.WatchSyncProtocol.shouldTransmit(
                previousSignature = lastWatchPayloadSignature,
                newSignature = signature,
                lastSentMs = lastWatchAutoPushMs,
                nowMs = now,
                urgent = urgent
            )
        ) {
            return _uiState.value.watchLastExportJson
        }
        val wireJson = if (force) snapshot.toJsonString() else snapshot.toCompactJsonString()
        lastWatchPayloadSignature = signature
        lastWatchAutoPushMs = now
        val token = com.example.howapp.data.WatchSyncProtocol.getOrCreateBridgeToken(prefs)
        runCatching {
            val intent = android.content.Intent(com.example.howapp.data.WatchSyncProtocol.ACTION_WATCH_PUSH_STATE).apply {
                putExtra(com.example.howapp.data.WatchSyncProtocol.EXTRA_PAYLOAD, wireJson)
                putExtra(com.example.howapp.data.WatchSyncProtocol.EXTRA_BRIDGE_TOKEN, token)
            }
            context.applicationContext.sendBroadcast(intent)
        }
        prefs.edit()
            .putLong(com.example.howapp.data.WatchSyncProtocol.PREF_LAST_SYNC_MS, now)
            .putString(com.example.howapp.data.WatchSyncProtocol.PREF_LAST_EXPORT_JSON, wireJson)
            .apply()
        _uiState.value = s.copy(
            watchLastSyncMs = now,
            watchLastExportJson = wireJson,
            watchSyncStatus = if (force) {
                "Đã tạo & phát gói SYNC_STATE sang cầu nối Mi Band 9."
            } else {
                "Đã tự gửi gói gọn (${wireJson.toByteArray(Charsets.UTF_8).size} byte) sang Mi Band 9."
            }
        )
        return wireJson
    }

    private fun observeIncomingWatchReports() {
        viewModelScope.launch {
            com.example.howapp.data.WatchSyncReceiver.incomingReports.collect { payload ->
                val applied = applyWatchReportJson(payload)
                prefs.edit().remove(com.example.howapp.data.WatchSyncProtocol.PREF_PENDING_REPORT_JSON).apply()
                if (applied) {
                    appContext?.let { ctx ->
                        buildAndPushWatchSnapshot(ctx, force = false)
                    }
                }
            }
        }
    }

    fun consumePendingWatchReport() {
        val pending = prefs.getString(com.example.howapp.data.WatchSyncProtocol.PREF_PENDING_REPORT_JSON, null)
        if (!pending.isNullOrBlank()) {
            val applied = applyWatchReportJson(pending)
            prefs.edit().remove(com.example.howapp.data.WatchSyncProtocol.PREF_PENDING_REPORT_JSON).apply()
            if (applied) {
                appContext?.let { buildAndPushWatchSnapshot(it, force = false) }
            }
        }
    }

    fun applyWatchReportJson(rawJson: String): Boolean {
        when (val parsed = com.example.howapp.data.WatchSyncProtocol.parseWatchReport(rawJson)) {
            is com.example.howapp.data.WatchSyncProtocol.ParseResult.Error -> {
                _uiState.value = _uiState.value.copy(watchSyncStatus = parsed.message)
                return false
            }
            is com.example.howapp.data.WatchSyncProtocol.ParseResult.Success -> {
                val report = parsed.report
                val lastTs = prefs.getLong(com.example.howapp.data.WatchSyncProtocol.PREF_LAST_REPORT_TS, 0L)
                if (report.timestamp > 0L && report.timestamp == lastTs) {
                    _uiState.value = _uiState.value.copy(
                        watchSyncStatus = "Gói đồng bộ này đã được áp dụng trước đó."
                    )
                    return false
                }

                val s = _uiState.value
                val pathMult = if (s.currentPath == CultivationPath.DEMONIC) 3.0f else 1.0f
                val weatherMult = s.currentWeather?.type?.expMultiplier ?: 1.0f
                val linhDiaMult = runCatching { linhDiaBonusProvider() }.getOrDefault(1.0f)
                val stepExp = report.deltaSteps * 0.1f * pathMult * weatherMult * linhDiaMult
                val meditationExp = report.meditationMinutes * 4.0f * linhDiaMult
                val gainedExp = stepExp + meditationExp
                val newTotalExp = s.totalExp + gainedExp

                val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                val qiGain = report.deltaSteps * 0.002f + report.meditationMinutes * 0.08f
                val addedYang = if (CultivationUtils.isYang(hour)) qiGain else 0f
                val addedYin = if (CultivationUtils.isYin(hour)) qiGain else 0f

                val addedWis = report.meditationMinutes * 0.04f
                val addedWil = report.meditationMinutes * 0.05f
                val addedInt = report.meditationMinutes * 0.03f
                val addedCon = if (report.spo2 > 95) 0.02f else 0f
                val addedRes = (if (report.minHeartRate in 40..65) 0.1f else 0f) + if (report.spo2 > 95) 0.01f else 0f
                val readyBreakthrough = s.showBreakthrough || newTotalExp >= s.expGoal
                val now = System.currentTimeMillis()

                _uiState.value = s.copy(
                    totalExp = newTotalExp,
                    steps = s.steps + report.deltaSteps,
                    heartRate = if (report.avgHeartRate > 0) report.avgHeartRate else s.heartRate,
                    heartRateMax = if (report.maxHeartRate > s.heartRateMax) report.maxHeartRate else s.heartRateMax,
                    heartRateMin = if (report.minHeartRate > 0 && (s.heartRateMin == 0 || report.minHeartRate < s.heartRateMin)) report.minHeartRate else s.heartRateMin,
                    spo2 = if (report.spo2 > 0) report.spo2 else s.spo2,
                    statWIS = s.statWIS + addedWis,
                    statWIL = s.statWIL + addedWil,
                    statINT = s.statINT + addedInt,
                    statCON = s.statCON + addedCon,
                    statRES = s.statRES + addedRes,
                    yinEnergy = s.yinEnergy + addedYin,
                    yangEnergy = s.yangEnergy + addedYang,
                    showBreakthrough = readyBreakthrough,
                    watchLastSyncMs = now,
                    watchSyncStatus = "Đã đồng bộ từ ${report.source}: +${report.deltaSteps} bước, +${report.meditationMinutes}p tĩnh tọa (+${"%.1f".format(gainedExp)} EXP)."
                )
                updateCultivationPath()
                prefs.edit()
                    .putLong(com.example.howapp.data.WatchSyncProtocol.PREF_LAST_SYNC_MS, now)
                    .putLong(com.example.howapp.data.WatchSyncProtocol.PREF_LAST_REPORT_TS, report.timestamp)
                    .apply()
                saveAllDataToPrefs()
                return true
            }
        }
    }

    fun setShowSyncSettings(show: Boolean) {
        _uiState.value = _uiState.value.copy(showSyncSettings = show)
    }

    fun setShowDiagnostics(show: Boolean) {
        _uiState.value = _uiState.value.copy(showDiagnostics = show)
        if (show) refreshDiagnostics()
    }

    private fun refreshDiagnostics() {
        _uiState.update { it.copy(rawHealthData = null) }
        viewModelScope.launch {
            try {
                val result = healthManager.fetchHealthData()
                _uiState.update { it.copy(rawHealthData = result) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("CultivationViewModel", "refreshDiagnostics failed: ${e.message}")
            }
        }
    }

    fun setShowAttributesPopup(show: Boolean) {
        _uiState.value = _uiState.value.copy(showAttributesPopup = show)
    }

    fun dismissBreakthrough() {
        _uiState.value = _uiState.value.copy(showBreakthrough = false)
    }

    fun startTribulation() {
        _uiState.value = _uiState.value.copy(showTribulation = true, tribulationSuccess = null)
    }

    fun resolveTribulation() {
        val s = _uiState.value
        
        // Phá Cảnh Đan bảo đảm vượt kiếp một lần. Kiểm tra trước khi tung xúc xắc, và chỉ tiêu
        // dược lực khi con đường thật sự có rủi ro — Tiên Đạo vốn 100% thì uống đan là phí.
        val pathIsRisky = s.currentPath != CultivationPath.ORTHODOX
        val shielded = pathIsRisky && tribulationShieldConsumer()

        // Logic tỉ lệ thành công theo Con Đường (Master Design)
        val success = shielded || when(s.currentPath) {
            CultivationPath.ORTHODOX -> true // Tiên Đạo an toàn 100%
            CultivationPath.DEMONIC -> (0..100).random() < 40 // Ma Đạo rủi ro cao (40%)
            CultivationPath.CHAOS -> (0..100).random() < 25 // Song Tu thiên kiếp cực nặng (25%)
        }
        
        if (success) {
            val nextLevel = s.level + 1
            _uiState.value = _uiState.value.copy(
                level = nextLevel,
                tribulationSuccess = true,
                totalExp = 0f, 
                expGoal = (nextLevel * nextLevel * 100f).coerceAtLeast(100f),
                statCON = s.statCON + 1.0f 
            )
        } else {
            _uiState.value = _uiState.value.copy(
                tribulationSuccess = false,
                statCON = (s.statCON - 0.5f).coerceAtLeast(10f) 
            )
        }
        saveAllDataToPrefs()
    }

    fun dismissTribulation() {
        _uiState.value = _uiState.value.copy(showTribulation = false)
    }

    fun setShowHeartRateDetail(show: Boolean) {
        _uiState.value = _uiState.value.copy(showHeartRateDetail = show)
    }

    fun setShowSleepDetail(show: Boolean) {
        _uiState.value = _uiState.value.copy(showSleepDetail = show)
    }

    fun updateAvatar(uri: String) {
        prefs.edit().putString("USER_AVATAR", uri).apply()
        _uiState.value = _uiState.value.copy(avatarUri = uri)
    }

    fun updateUserName(name: String) {
        prefs.edit().putString("USER_NAME", name).apply()
        _uiState.value = _uiState.value.copy(userName = name)
    }

    fun setShowTodayDetail(show: Boolean) {
        _uiState.value = _uiState.value.copy(showTodayDetail = show)
    }

    fun setShowSPO2Detail(show: Boolean) {
        _uiState.value = _uiState.value.copy(showSPO2Detail = show)
    }

    fun setShowStressDetail(show: Boolean) {
        _uiState.value = _uiState.value.copy(showStressDetail = show)
    }

    fun setShowRealmDetail(show: Boolean) {
        _uiState.value = _uiState.value.copy(showRealmDetail = show)
    }

    fun setShowHistoryLog(show: Boolean) {
        _uiState.value = _uiState.value.copy(showHistoryLog = show)
    }

    fun setShowQiDetail(show: Boolean) {
        _uiState.value = _uiState.value.copy(showQiDetail = show)
        if (show) updateSelectedPeriod(_uiState.value.selectedPeriod)
    }

    fun setSelectedTab(index: Int) {
        if (_uiState.value.selectedTab == index) return
        _uiState.value = _uiState.value.copy(selectedTab = index)
    }

    fun setShowQuests(show: Boolean) {
        _uiState.value = _uiState.value.copy(showQuests = show)
    }

    fun updateSelectedPeriod(period: StatPeriod) {
        _uiState.update { it.copy(selectedPeriod = period, isStatsLoading = true) }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val endTime = LocalDateTime.now()
                val (startTime, slicer) = when (period) {
                    StatPeriod.DAY -> endTime.withHour(0).withMinute(0) to Period.ofDays(1)
                    StatPeriod.WEEK -> endTime.minusDays(7) to Period.ofDays(1)
                    StatPeriod.MONTH -> endTime.minusDays(30) to Period.ofDays(1)
                    StatPeriod.YEAR -> endTime.minusYears(1) to Period.ofMonths(1)
                }

                // Lấy dữ liệu Ngày hiện tại nếu là DAY
                if (period == StatPeriod.DAY) {
                    val hourlySteps = healthManager.fetchHourlySteps()
                    val hourlySPO2 = healthManager.fetchHourlySPO2()
                    val hourlyStress = healthManager.fetchHourlyStress()

                    _uiState.update {
                        it.copy(
                            hourlySteps = hourlySteps,
                            hourlySPO2 = hourlySPO2,
                            hourlyStress = hourlyStress,
                            isStatsLoading = false
                        )
                    }
                } else {
                    val steps = healthManager.fetchStepsByPeriod(startTime, endTime, slicer)
                    val hr = healthManager.fetchHeartRateByPeriod(startTime, endTime, slicer)
                    val spo2 = healthManager.fetchSPO2ByPeriod(startTime, endTime, slicer)
                    val stress = healthManager.fetchStressByPeriod(startTime, endTime, slicer)
                    val sleep = healthManager.fetchSleepByPeriod(startTime, endTime, slicer)

                    // Thống kê Linh Khí: Nếu chưa có Snapshot, sẽ tự động ước tính từ Steps
                    val qi = estimateQiHistoryFromSteps(steps, period)

                    _uiState.update {
                        it.copy(
                            historicalSteps = steps,
                            historicalHeartRate = hr,
                            historicalSPO2 = spo2,
                            historicalStress = stress,
                            historicalSleep = sleep,
                            historicalQi = qi,
                            isStatsLoading = false
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("CultivationViewModel", "updateSelectedPeriod failed: ${e.message}")
                _uiState.update { it.copy(isStatsLoading = false) }
            }
        }
    }

    private fun estimateQiHistoryFromSteps(steps: List<StatBucket>, period: StatPeriod): List<com.example.howapp.data.QiStatBucket> {
        val history = mutableListOf<com.example.howapp.data.QiStatBucket>()
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val calendar = Calendar.getInstance()

        val iterations = when(period) {
            StatPeriod.WEEK -> 7
            StatPeriod.MONTH -> 30
            StatPeriod.YEAR -> 12
            else -> 7
        }
        
        for (i in 0 until iterations) {
            val dateStr = sdf.format(calendar.time)
            val label = if (period == StatPeriod.YEAR) "${calendar.get(Calendar.MONTH) + 1}/${calendar.get(Calendar.YEAR)}"
                        else "${calendar.get(Calendar.DAY_OF_MONTH)}/${calendar.get(Calendar.MONTH) + 1}"
            
            val qiMap = QiType.entries.associateWith { type ->
                prefs.getFloat("DAILY_QI_${dateStr}_${type.name}", 0f)
            }.toMutableMap()
            
            if (qiMap.values.sum() < 0.1f) {
                val bucketValue = steps.find { it.label == label }?.value ?: 0f
                if (bucketValue > 0) {
                    val baseQi = bucketValue * 0.001f
                    QiType.entries.forEach { t -> if(t != QiType.CHAOS) qiMap[t] = baseQi / 5f }
                }
            }
            
            if (qiMap.values.any { it > 0 }) {
                history.add(com.example.howapp.data.QiStatBucket(label, qiMap))
            }
            
            if (period == StatPeriod.YEAR) calendar.add(Calendar.MONTH, -1)
            else calendar.add(Calendar.DAY_OF_YEAR, -1)
        }
        return history.reversed()
    }

    fun checkHealthPermissions() {
        viewModelScope.launch {
            try {
                val hasPerms = healthManager.hasAllPermissions()
                _uiState.update { it.copy(hasHealthPermissions = hasPerms) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("CultivationViewModel", "checkHealthPermissions failed: ${e.message}")
            }
        }
    }

    fun performRebirth() {
        if (_uiState.value.isSyncing) return
        _uiState.update { it.copy(isSyncing = true) }
        viewModelScope.launch {
            try {
                val history = healthManager.fetchHistoricalSummary(30)
                if (history != null) {
                    val calculatedExp = history.steps * 0.05f
                    val newLevel = if (calculatedExp < 1f) 1 else (kotlin.math.sqrt(calculatedExp.toDouble())).toInt().coerceAtLeast(1)
                    val newSTR = 10f + (history.calories / 500f)
                    val newDEX = 10f + (history.steps / 2000f)
                    val newCON = 10f + (history.sleepDurationMinutes / 300f)
                    val newINT = 10f + (history.sleepDurationMinutes / 1000f)
                    val newWIS = 10f + (newLevel * 0.5f)
                    val newWIL = 12f
                    val newLUK = 10f + (if (history.steps > 100000) 5f else 0f)

                    // Tái đúc cả kho Linh Khí tích lũy dựa trên công đức cũ (Master Design 3.1)
                    val estimatedTotalQi = history.steps * 0.001f
                    val newAccQi = QiType.entries.associateWith { estimatedTotalQi / 5f }.toMutableMap()
                    newAccQi[QiType.CHAOS] = 0f

                    _uiState.update {
                        it.copy(
                            level = newLevel,
                            totalExp = calculatedExp,
                            expGoal = (newLevel * newLevel * 100f).coerceAtLeast(100f),
                            statSTR = newSTR,
                            statDEX = newDEX,
                            statCON = newCON,
                            statINT = newINT,
                            statWIS = newWIS,
                            statWIL = newWIL,
                            statCHA = 10f,
                            statLUK = newLUK,
                            statPER = 10f,
                            statRES = 10f,
                            yinEnergy = 0f,
                            yangEnergy = 0f,
                            accumulatedQi = newAccQi,
                            steps = history.steps,
                            calories = history.calories,
                            sleepMinutes = history.sleepDurationMinutes
                        )
                    }

                    refreshDominantQi()

                    val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                    prefs.edit().apply {
                        putString("LAST_SYNC_DATE", todayStr)
                        (0..23).forEach { hour -> remove("HOURLY_STEPS_$hour") }
                    }.apply()

                    saveAllDataToPrefs()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("CultivationViewModel", "performRebirth failed: ${e.message}")
            } finally {
                _uiState.update { it.copy(isSyncing = false) }
            }
        }
    }

    fun dismissCultivationReport() {
        _uiState.update { it.copy(showCultivationReport = false) }
    }

    override fun onCleared() {
        runCatching { bleManager.disconnect() }
        super.onCleared()
    }
}

data class CultivationUiState(
    val userName: String = "Đạo Hữu",
    val selectedTab: Int = 0,
    val level: Int = 1,
    val totalExp: Float = 0f,
    val expGoal: Float = 1000f,

    // --- Thập Đại Thuộc Tính (10 RPG Stats) ---
    val statSTR: Float = 10f, 
    val statDEX: Float = 10f, 
    val statCON: Float = 10f, 
    val statINT: Float = 10f, 
    val statWIS: Float = 10f, 
    val statWIL: Float = 10f, 
    val statCHA: Float = 10f, 
    val statLUK: Float = 10f, 
    val statPER: Float = 10f, 
    val statRES: Float = 10f, 
    
    // --- Con Đường Tu Hành ---
    val currentPath: CultivationPath = CultivationPath.ORTHODOX,
    val yinEnergy: Float = 0f,
    val yangEnergy: Float = 0f,
    val dominantQi: QiType = QiType.EARTH,
    val accumulatedQi: Map<QiType, Float> = emptyMap(),
    val syncMessage: String? = null,
    val currentWeather: WeatherInfo? = null,
    val lastCultivationReport: Map<QiType, Float> = emptyMap(),
    val showCultivationReport: Boolean = false,

    val steps: Int = 0,
    val heartRate: Int = 0,
    val calories: Float = 0f,
    val spo2: Int = 0,
    val distance: Double = 0.0,
    val elevation: Double = 0.0,
    val sleepMinutes: Int = 0,
    val activeMinutes: Int = 0,
    val stressLevel: Int = 0,
    val vitality: Int = 0,
    val isSyncing: Boolean = false,
    val showBreakthrough: Boolean = false,
    val showAttributesPopup: Boolean = false,
    val showSyncSettings: Boolean = false,
    val syncMode: Int = 0,
    val bleAuthKey: String = "",
    val selectedBleDeviceAddress: String = "",
    val isScanning: Boolean = false,
    val discoveredDevices: List<BluetoothDevice> = emptyList(),
    val connectionState: String = "Chưa kết nối",
    val avatarUri: String = "",
    val showDiagnostics: Boolean = false,
    val rawHealthData: com.example.howapp.data.HealthDataResult? = null,
    val showHeartRateDetail: Boolean = false,
    val showSleepDetail: Boolean = false,
    val showTodayDetail: Boolean = false,
    val showRealmDetail: Boolean = false,
    val showHistoryLog: Boolean = false,
    val showQuests: Boolean = false,
    val showSPO2Detail: Boolean = false,
    val showStressDetail: Boolean = false,
    val isStatsLoading: Boolean = false,
    val hasHealthPermissions: Boolean = false,

    // --- Vitality Stats (Master Design 6) ---
    val currentHp: Float = 1000f,
    val maxHp: Float = 1000f,
    val currentMp: Float = 1000f,
    val maxMp: Float = 1000f,
    val currentSp: Int = 100,
    val activeBuffs: Set<com.example.howapp.data.BuffType> = emptySet(),

    val heartRateMax: Int = 0,
    val heartRateMin: Int = 0,
    val showTribulation: Boolean = false,
    val tribulationSuccess: Boolean? = null,
    val selectedPeriod: StatPeriod = StatPeriod.DAY,
    val historicalSteps: List<StatBucket> = emptyList(),
    val historicalHeartRate: List<StatBucket> = emptyList(),
    val historicalSPO2: List<StatBucket> = emptyList(),
    val historicalStress: List<StatBucket> = emptyList(),
    val historicalSleep: List<StatBucket> = emptyList(),
    val historicalQi: List<QiStatBucket> = emptyList(),
    val showQiDetail: Boolean = false,
    val hourlySteps: List<com.example.howapp.data.HourlyStepsData> = emptyList(),
    val hourlySPO2: List<com.example.howapp.data.HourlySPO2Data> = emptyList(),
    val hourlyStress: List<com.example.howapp.data.HourlyStressData> = emptyList(),
    val heartRateHistory: List<Int> = emptyList(),
    val sleepStages: List<SleepStageData> = emptyList(),

    // --- Mi Band 9 Companion / Vela Sync ---
    val watchAlertsEnabled: Boolean = true,
    val watchLastSyncMs: Long = 0L,
    val watchSyncStatus: String? = null,
    val watchLastExportJson: String = "",
    val watchBridgeToken: String = "",

    // --- Gnavi Bridge Connection ---
    val gnaviBridgeEnabled: Boolean = true,
    val gnaviBandName: String = "",
    val gnaviBandAddress: String = "",
    val bondedWearables: List<BondedWearableInfo> = emptyList(),
    val hasBluetoothConnectPerm: Boolean = false,
    val isBluetoothEnabled: Boolean = false,
    val gnaviLogFileName: String = "",
    val gnaviLogImportStatus: String? = null,
    val isImportingGnaviLog: Boolean = false,
    val bleLogs: List<String> = emptyList(),
    val isBleEncrypted: Boolean = false,
    val rpkBleTransferStatus: String? = null,
    val dailyStreakDays: Int = 0,
    val dailyGoalMetToday: Boolean = false
)

data class BondedWearableInfo(
    val name: String,
    val address: String
)
