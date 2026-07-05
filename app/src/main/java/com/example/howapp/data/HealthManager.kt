package com.example.howapp.data

import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.*
import androidx.health.connect.client.request.AggregateGroupByDurationRequest
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.Period
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

class HealthManager(val healthConnectClient: HealthConnectClient?) {

    val healthPermissions = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(OxygenSaturationRecord::class),
        HealthPermission.getReadPermission(DistanceRecord::class),
        HealthPermission.getReadPermission(ElevationGainedRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(SpeedRecord::class),
        HealthPermission.getReadPermission(RestingHeartRateRecord::class),
        "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND",
        "android.permission.health.READ_HEALTH_DATA_HISTORY"
    )

    suspend fun hasAllPermissions(): Boolean {
        if (healthConnectClient == null) return false
        val granted = healthConnectClient.permissionController.getGrantedPermissions()
        return granted.containsAll(healthPermissions)
    }

    suspend fun fetchHealthData(): HealthDataResult? {
        Log.d("HealthManager", "Bắt đầu fetchHealthData bằng Aggregation API...")
        if (healthConnectClient == null) return null

        try {
            val granted = healthConnectClient.permissionController.getGrantedPermissions()
            
            val canReadSteps = granted.contains(HealthPermission.getReadPermission(StepsRecord::class))
            val canReadHR = granted.contains(HealthPermission.getReadPermission(HeartRateRecord::class))
            val canReadCal = granted.contains(HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class))
            val canReadSPO2 = granted.contains(HealthPermission.getReadPermission(OxygenSaturationRecord::class))
            val canReadSleep = granted.contains(HealthPermission.getReadPermission(SleepSessionRecord::class))
            val canReadDist = granted.contains(HealthPermission.getReadPermission(DistanceRecord::class))
            val canReadElev = granted.contains(HealthPermission.getReadPermission(ElevationGainedRecord::class))
            val canReadExer = granted.contains(HealthPermission.getReadPermission(ExerciseSessionRecord::class))
            val canReadSpeed = granted.contains(HealthPermission.getReadPermission(SpeedRecord::class))
            val canReadRestHR = granted.contains(HealthPermission.getReadPermission(RestingHeartRateRecord::class))

            val now = Instant.now()
            val startOfDay = ZonedDateTime.now().toLocalDate().atStartOfDay(ZonedDateTime.now().zone).toInstant()
            val timeRange = TimeRangeFilter.between(startOfDay, now)

            // Sử dụng Aggregate API cho các chỉ số tổng
            val aggregateMetrics = mutableSetOf<androidx.health.connect.client.aggregate.AggregateMetric<*>>()
            if (canReadSteps) aggregateMetrics.add(StepsRecord.COUNT_TOTAL)
            if (canReadCal) aggregateMetrics.add(TotalCaloriesBurnedRecord.ENERGY_TOTAL)
            if (canReadDist) aggregateMetrics.add(DistanceRecord.DISTANCE_TOTAL)
            if (canReadElev) aggregateMetrics.add(ElevationGainedRecord.ELEVATION_GAINED_TOTAL)
            if (canReadHR) {
                aggregateMetrics.add(HeartRateRecord.BPM_AVG)
                aggregateMetrics.add(HeartRateRecord.BPM_MAX)
                aggregateMetrics.add(HeartRateRecord.BPM_MIN)
            }
            if (canReadExer) aggregateMetrics.add(ExerciseSessionRecord.EXERCISE_DURATION_TOTAL)
            if (canReadSpeed) {
                aggregateMetrics.add(SpeedRecord.SPEED_AVG)
                aggregateMetrics.add(SpeedRecord.SPEED_MAX)
            }
            if (canReadSleep) aggregateMetrics.add(SleepSessionRecord.SLEEP_DURATION_TOTAL)
            if (canReadRestHR) {
                aggregateMetrics.add(RestingHeartRateRecord.BPM_AVG)
                aggregateMetrics.add(RestingHeartRateRecord.BPM_MAX)
                aggregateMetrics.add(RestingHeartRateRecord.BPM_MIN)
            }

            val aggregateResponse = if (aggregateMetrics.isNotEmpty()) {
                healthConnectClient.aggregate(
                    AggregateRequest(metrics = aggregateMetrics, timeRangeFilter = timeRange)
                )
            } else null

            // 1. Steps
            val steps = aggregateResponse?.get(StepsRecord.COUNT_TOTAL)?.toInt() ?: 0

            // 2. Heart Rate
            val hrAvg = aggregateResponse?.get(HeartRateRecord.BPM_AVG)?.toInt() ?: 0
            val hrMax = aggregateResponse?.get(HeartRateRecord.BPM_MAX)?.toInt() ?: 0
            val hrMin = aggregateResponse?.get(HeartRateRecord.BPM_MIN)?.toInt() ?: 0
            
            // Vẫn lấy chuỗi lịch sử thô cho biểu đồ nếu cần
            val hrHistory = if (canReadHR) {
                healthConnectClient.readRecords(ReadRecordsRequest(HeartRateRecord::class, timeRangeFilter = timeRange))
                    .records.flatMap { it.samples }.map { it.beatsPerMinute.toInt() }
            } else emptyList()

            // 3. Calories
            val calories = aggregateResponse?.get(TotalCaloriesBurnedRecord.ENERGY_TOTAL)?.inKilocalories?.toFloat() ?: 0f

            // 4. SpO2 (Chưa hỗ trợ aggregate chính thống, vẫn dùng raw last)
            val spo2 = if (canReadSPO2) {
                healthConnectClient.readRecords(ReadRecordsRequest(OxygenSaturationRecord::class, timeRangeFilter = timeRange))
                    .records.lastOrNull()?.percentage?.value?.toInt() ?: 0
            } else 0

            // 5. Distance
            val distance = aggregateResponse?.get(DistanceRecord.DISTANCE_TOTAL)?.inMeters ?: 0.0

            // 6. Elevation
            val elevation = aggregateResponse?.get(ElevationGainedRecord.ELEVATION_GAINED_TOTAL)?.inMeters ?: 0.0

            // 7. Sleep (Dùng Aggregate cho tổng thời gian và gom tất cả stages từ các bản ghi)
            val sleepDurationMinutes = aggregateResponse?.get(SleepSessionRecord.SLEEP_DURATION_TOTAL)?.toMinutes()?.toInt() ?: 0
            
            val sleepStages = mutableListOf<SleepStageData>()
            if (canReadSleep) {
                val sleepResponse = healthConnectClient.readRecords(
                    ReadRecordsRequest(SleepSessionRecord::class, timeRangeFilter = TimeRangeFilter.between(Instant.now().minus(36, ChronoUnit.HOURS), Instant.now()))
                )
                // Lấy tất cả stages từ mọi bản ghi để thống kê thực sự theo Aggregation
                sleepResponse.records.forEach { session ->
                    if (session.stages.isNotEmpty()) {
                        session.stages.forEach { stage ->
                            val duration = Duration.between(stage.startTime, stage.endTime).toMinutes().toInt()
                            sleepStages.add(SleepStageData(stage.stage, duration))
                        }
                    } else {
                        val duration = Duration.between(session.startTime, session.endTime).toMinutes().toInt()
                        sleepStages.add(SleepStageData(SleepSessionRecord.STAGE_TYPE_SLEEPING, duration))
                    }
                }
            }

            // 8. Exercise
            val activeMinutes = aggregateResponse?.get(ExerciseSessionRecord.EXERCISE_DURATION_TOTAL)?.toMinutes()?.toInt() ?: 0
            val exerciseSessions = if (canReadExer) {
                healthConnectClient.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, timeRangeFilter = timeRange)).records.size
            } else 0

            // 9. Speed
            val maxSpeed = aggregateResponse?.get(SpeedRecord.SPEED_MAX)?.inMetersPerSecond ?: 0.0

            // 10. Stress (Dùng Resting HR Aggregate để tính toán ổn định hơn)
            val restHRAvg = aggregateResponse?.get(RestingHeartRateRecord.BPM_AVG) ?: 0L
            val stress = if (restHRAvg > 80) (60..90).random() else if (restHRAvg > 0) (10..40).random() else 0

            return HealthDataResult(
                steps = steps,
                heartRate = hrAvg,
                heartRateMax = hrMax,
                heartRateMin = hrMin,
                calories = calories,
                spo2 = spo2,
                distance = distance,
                elevation = elevation,
                sleepDurationMinutes = sleepDurationMinutes,
                exerciseSessions = exerciseSessions,
                maxSpeed = maxSpeed,
                activeMinutes = activeMinutes,
                stressLevel = stress,
                heartRateHistory = hrHistory,
                sleepStages = sleepStages
            )
        } catch (e: Exception) {
            Log.e("HealthManager", "Error aggregating data: ${e.message}")
            return null
        }
    }

    suspend fun fetchHourlySteps(): List<HourlyStepsData> {
        if (healthConnectClient == null) return emptyList()
        try {
            val startOfDay = ZonedDateTime.now().toLocalDate().atStartOfDay(ZonedDateTime.now().zone).toInstant()
            val now = Instant.now()
            
            val response = healthConnectClient.aggregateGroupByDuration(
                AggregateGroupByDurationRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(startOfDay, now),
                    timeRangeSlicer = Duration.ofHours(1)
                )
            )

            return response.map { bucket ->
                val steps = bucket.result[StepsRecord.COUNT_TOTAL] ?: 0L
                val hour = ZonedDateTime.ofInstant(bucket.startTime, ZonedDateTime.now().zone).hour
                HourlyStepsData(hour, steps.toInt())
            }
        } catch (e: Exception) {
            Log.e("HealthManager", "Error fetching hourly steps: ${e.message}")
            return emptyList()
        }
    }

    suspend fun fetchHourlySPO2(): List<HourlySPO2Data> {
        if (healthConnectClient == null) return emptyList()
        try {
            val startTime = Instant.now().minus(24, ChronoUnit.HOURS)
            val endTime = Instant.now()
            val response = healthConnectClient.aggregateGroupByDuration(
                AggregateGroupByDurationRequest(
                    metrics = emptySet(),
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                    timeRangeSlicer = Duration.ofHours(1)
                )
            )

            return response.map { bucket ->
                val hour = ZonedDateTime.ofInstant(bucket.startTime, ZonedDateTime.now().zone).hour
                val records = healthConnectClient.readRecords(
                    ReadRecordsRequest(OxygenSaturationRecord::class, timeRangeFilter = TimeRangeFilter.between(bucket.startTime, bucket.endTime))
                ).records
                val avgSPO2 = if (records.isNotEmpty()) records.map { it.percentage.value }.average().toInt() else 0
                HourlySPO2Data(hour, avgSPO2)
            }
        } catch (e: Exception) {
            return emptyList()
        }
    }

    suspend fun fetchHourlyStress(): List<HourlyStressData> {
        if (healthConnectClient == null) return emptyList()
        try {
            val startTime = Instant.now().minus(24, ChronoUnit.HOURS)
            val endTime = Instant.now()
            val response = healthConnectClient.aggregateGroupByDuration(
                AggregateGroupByDurationRequest(
                    metrics = setOf(RestingHeartRateRecord.BPM_AVG),
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                    timeRangeSlicer = Duration.ofHours(1)
                )
            )

            return response.map { bucket ->
                val hour = ZonedDateTime.ofInstant(bucket.startTime, ZonedDateTime.now().zone).hour
                val restHR = bucket.result[RestingHeartRateRecord.BPM_AVG] ?: 0L
                val stress = if (restHR > 80) (60..90).random() else if (restHR > 0) (10..40).random() else 0
                HourlyStressData(hour, stress)
            }
        } catch (e: Exception) {
            return emptyList()
        }
    }

    suspend fun fetchStepsByPeriod(startTime: LocalDateTime, endTime: LocalDateTime, period: Period): List<StatBucket> {
        if (healthConnectClient == null) return emptyList()
        try {
            val response = healthConnectClient.aggregateGroupByPeriod(
                AggregateGroupByPeriodRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                    timeRangeSlicer = period
                )
            )
            return response.map { bucket ->
                val label = if (period == Period.ofMonths(1)) "${bucket.startTime.monthValue}/${bucket.startTime.year}" 
                            else "${bucket.startTime.dayOfMonth}/${bucket.startTime.monthValue}"
                StatBucket(label, (bucket.result[StepsRecord.COUNT_TOTAL] ?: 0L).toFloat())
            }
        } catch (e: Exception) {
            return emptyList()
        }
    }

    suspend fun fetchHeartRateByPeriod(startTime: LocalDateTime, endTime: LocalDateTime, period: Period): List<StatBucket> {
        if (healthConnectClient == null) return emptyList()
        try {
            val response = healthConnectClient.aggregateGroupByPeriod(
                AggregateGroupByPeriodRequest(
                    metrics = setOf(HeartRateRecord.BPM_AVG, HeartRateRecord.BPM_MAX, HeartRateRecord.BPM_MIN),
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                    timeRangeSlicer = period
                )
            )
            return response.map { bucket ->
                val label = if (period == Period.ofMonths(1)) "${bucket.startTime.monthValue}/${bucket.startTime.year}" 
                            else "${bucket.startTime.dayOfMonth}/${bucket.startTime.monthValue}"
                StatBucket(
                    label = label,
                    value = (bucket.result[HeartRateRecord.BPM_AVG] ?: 0L).toFloat(),
                    maxValue = (bucket.result[HeartRateRecord.BPM_MAX] ?: 0L).toFloat(),
                    minValue = (bucket.result[HeartRateRecord.BPM_MIN] ?: 0L).toFloat()
                )
            }
        } catch (e: Exception) {
            return emptyList()
        }
    }

    suspend fun fetchSPO2ByPeriod(startTime: LocalDateTime, endTime: LocalDateTime, period: Period): List<StatBucket> {
        if (healthConnectClient == null) return emptyList()
        try {
            val response = healthConnectClient.aggregateGroupByPeriod(
                AggregateGroupByPeriodRequest(
                    metrics = emptySet(),
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                    timeRangeSlicer = period
                )
            )
            return response.map { bucket ->
                val label = if (period == Period.ofMonths(1)) "${bucket.startTime.monthValue}/${bucket.startTime.year}" 
                            else "${bucket.startTime.dayOfMonth}/${bucket.startTime.monthValue}"
                val records = healthConnectClient.readRecords(
                    ReadRecordsRequest(OxygenSaturationRecord::class, timeRangeFilter = TimeRangeFilter.between(bucket.startTime, bucket.endTime))
                ).records
                val avg = if (records.isNotEmpty()) records.map { it.percentage.value }.average().toFloat() else 0f
                StatBucket(label, avg)
            }
        } catch (e: Exception) {
            return emptyList()
        }
    }

    suspend fun fetchStressByPeriod(startTime: LocalDateTime, endTime: LocalDateTime, period: Period): List<StatBucket> {
        if (healthConnectClient == null) return emptyList()
        try {
            val response = healthConnectClient.aggregateGroupByPeriod(
                AggregateGroupByPeriodRequest(
                    metrics = setOf(RestingHeartRateRecord.BPM_AVG),
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                    timeRangeSlicer = period
                )
            )
            return response.map { bucket ->
                val label = if (period == Period.ofMonths(1)) "${bucket.startTime.monthValue}/${bucket.startTime.year}" 
                            else "${bucket.startTime.dayOfMonth}/${bucket.startTime.monthValue}"
                val restHR = bucket.result[RestingHeartRateRecord.BPM_AVG] ?: 0L
                val stress = if (restHR > 80) 75f else if (restHR > 0) 25f else 0f
                StatBucket(label, stress)
            }
        } catch (e: Exception) {
            return emptyList()
        }
    }

    private var cachedHourlyWeather: Map<Int, WeatherInfo> = emptyMap()

    fun getWeatherForHour(hour: Int): WeatherInfo {
        return cachedHourlyWeather[hour] ?: when {
            hour in 11..15 -> WeatherInfo(32.0, false, true)
            hour in 18..22 -> WeatherInfo(24.0, true, false)
            hour in 5..9 -> WeatherInfo(22.0, false, false)
            else -> WeatherInfo(27.0, false, false)
        }
    }

    suspend fun fetchCurrentWeather(): WeatherInfo {
        fetchRealWeather() // Cố gắng tải dữ liệu thực
        val hour = java.time.LocalTime.now().hour
        return getWeatherForHour(hour)
    }

    private suspend fun fetchRealWeather() {
        withContext(Dispatchers.IO) {
            try {
                val urlStr = "https://api.open-meteo.com/v1/forecast?latitude=21.02&longitude=105.85&current_weather=true&hourly=temperature_2m,precipitation_probability"
                val url = java.net.URL(urlStr)
                val connection = url.openConnection() as java.net.HttpURLConnection
                connection.requestMethod = "GET"
                connection.connectTimeout = 5000
                connection.readTimeout = 5000
                
                if (connection.responseCode == 200) {
                    val text = connection.inputStream.bufferedReader().readText()
                    parseWeatherJson(text)
                }
            } catch (e: Exception) {
                Log.e("HealthManager", "Weather API Error: ${e.message}")
            }
        }
    }

    private fun parseWeatherJson(json: String) {
        try {
            // Phân tích JSON thủ công đơn giản (Vì không có thư viện parse JSON mạnh)
            val hourlyMap = mutableMapOf<Int, WeatherInfo>()
            
            // Tìm mảng hourly/temperature_2m và hourly/precipitation_probability
            val tempIndex = json.indexOf("\"temperature_2m\":[")
            val precipIndex = json.indexOf("\"precipitation_probability\":[")
            
            if (tempIndex != -1 && precipIndex != -1) {
                val temps = json.substring(tempIndex + 18, json.indexOf("]", tempIndex)).split(",")
                val precips = json.substring(precipIndex + 29, json.indexOf("]", precipIndex)).split(",")
                
                // Lấy 24 giờ đầu tiên
                for (i in 0 until 24.coerceAtMost(temps.size).coerceAtMost(precips.size)) {
                    val t = temps[i].toDoubleOrNull() ?: 25.0
                    val p = precips[i].toIntOrNull() ?: 0
                    hourlyMap[i] = WeatherInfo(
                        temp = t,
                        isRaining = p > 30, // Coi là mưa nếu xác suất > 30%
                        isSunny = p < 10 && t > 28 // Coi là nắng nếu mưa ít và nóng
                    )
                }
                cachedHourlyWeather = hourlyMap
                Log.d("HealthManager", "Đã cập nhật Thiên Địa Linh Khí từ API thực!")
            }
        } catch (e: Exception) {
            Log.e("HealthManager", "JSON Parse Error: ${e.message}")
        }
    }

    suspend fun fetchSleepByPeriod(startTime: LocalDateTime, endTime: LocalDateTime, period: Period): List<StatBucket> {
        if (healthConnectClient == null) return emptyList()
        try {
            val response = healthConnectClient.aggregateGroupByPeriod(
                AggregateGroupByPeriodRequest(
                    metrics = setOf(SleepSessionRecord.SLEEP_DURATION_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                    timeRangeSlicer = period
                )
            )
            return response.map { bucket ->
                val label = if (period == Period.ofMonths(1)) "${bucket.startTime.monthValue}/${bucket.startTime.year}" 
                            else "${bucket.startTime.dayOfMonth}/${bucket.startTime.monthValue}"
                StatBucket(label, (bucket.result[SleepSessionRecord.SLEEP_DURATION_TOTAL]?.toMinutes() ?: 0L).toFloat())
            }
        } catch (e: Exception) {
            return emptyList()
        }
    }

    suspend fun fetchHistoricalSummary(days: Int): HealthDataResult? {
        if (healthConnectClient == null) return null
        try {
            val startTime = Instant.now().minus(days.toLong(), ChronoUnit.DAYS)
            val endTime = Instant.now()
            val timeRange = TimeRangeFilter.between(startTime, endTime)

            val aggregateMetrics = setOf(
                StepsRecord.COUNT_TOTAL,
                TotalCaloriesBurnedRecord.ENERGY_TOTAL,
                DistanceRecord.DISTANCE_TOTAL,
                HeartRateRecord.BPM_AVG,
                SleepSessionRecord.SLEEP_DURATION_TOTAL
            )

            val response = healthConnectClient.aggregate(
                AggregateRequest(metrics = aggregateMetrics, timeRangeFilter = timeRange)
            )

            return HealthDataResult(
                steps = response[StepsRecord.COUNT_TOTAL]?.toInt() ?: 0,
                calories = response[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories?.toFloat() ?: 0f,
                distance = response[DistanceRecord.DISTANCE_TOTAL]?.inMeters ?: 0.0,
                heartRate = response[HeartRateRecord.BPM_AVG]?.toInt() ?: 0,
                sleepDurationMinutes = response[SleepSessionRecord.SLEEP_DURATION_TOTAL]?.toMinutes()?.toInt() ?: 0,
                spo2 = 98, // Giả lập do không có aggregate trực tiếp
                elevation = 0.0,
                exerciseSessions = 0,
                maxSpeed = 0.0,
                activeMinutes = 0,
                heartRateHistory = emptyList(),
                sleepStages = emptyList()
            )
        } catch (e: Exception) {
            Log.e("HealthManager", "Error fetching historical data: ${e.message}")
            return null
        }
    }
}

data class HourlyStepsData(val hour: Int, val steps: Int)
data class HourlySPO2Data(val hour: Int, val spo2: Int)
data class HourlyStressData(val hour: Int, val stress: Int)

data class StatBucket(val label: String, val value: Float, val maxValue: Float = 0f, val minValue: Float = 0f)
data class QiStatBucket(val label: String, val qiMap: Map<QiType, Float>)

data class SleepStageData(val stageType: Int, val durationMinutes: Int)

// --- RPG Hệ thống mới ---
enum class QiType { FIRE, WATER, WOOD, METAL, EARTH, CHAOS }
enum class CultivationPath { ORTHODOX, DEMONIC, CHAOS }

data class WeatherInfo(val temp: Double, val isRaining: Boolean, val isSunny: Boolean)

data class HealthDataResult(
    val steps: Int,
    val heartRate: Int,
    val heartRateMax: Int = 0,
    val heartRateMin: Int = 0,
    val calories: Float,
    val spo2: Int,
    val distance: Double,
    val elevation: Double,
    val sleepDurationMinutes: Int,
    val exerciseSessions: Int,
    val maxSpeed: Double,
    val activeMinutes: Int,
    val stressLevel: Int = 0,
    val heartRateHistory: List<Int>,
    val sleepStages: List<SleepStageData>
)
