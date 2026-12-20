package com.example.howapp.data

import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import com.example.howapp.data.map.LocationTrackingService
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
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

// Dùng khi chưa có GPS fix (lần chạy đầu, hoặc người chơi từ chối quyền vị trí).
private const val FALLBACK_WEATHER_LAT = 21.02
private const val FALLBACK_WEATHER_LNG = 105.85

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

    private suspend fun getGrantedPermissionsSafe(): Set<String> {
        val client = healthConnectClient ?: return emptySet()
        return runCatching { client.permissionController.getGrantedPermissions() }
            .getOrElse { emptySet() }
    }

    private suspend fun hasReadPermission(recordType: kotlin.reflect.KClass<out Record>): Boolean {
        return getGrantedPermissionsSafe().contains(HealthPermission.getReadPermission(recordType))
    }

    suspend fun hasAllPermissions(): Boolean = withContext(Dispatchers.IO) {
        if (healthConnectClient == null) return@withContext false
        try {
            val granted = healthConnectClient.permissionController.getGrantedPermissions()
            granted.containsAll(healthPermissions)
        } catch (e: Exception) {
            Log.w("HealthManager", "Error checking Health Connect permissions: ${e.message}")
            false
        }
    }

    suspend fun fetchHealthData(): HealthDataResult? = withContext(Dispatchers.IO) {
        Log.d("HealthManager", "Bắt đầu fetchHealthData bằng Aggregation API...")
        if (healthConnectClient == null) return@withContext null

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
                            val duration = Duration.between(stage.startTime, stage.endTime).toMinutes().toInt().coerceAtLeast(0)
                            if (duration > 0) sleepStages.add(SleepStageData(stage.stage, duration))
                        }
                    } else {
                        val duration = Duration.between(session.startTime, session.endTime).toMinutes().toInt().coerceAtLeast(0)
                        if (duration > 0) sleepStages.add(SleepStageData(SleepSessionRecord.STAGE_TYPE_SLEEPING, duration))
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

            // 10. Chỉ số căng thẳng ước tính xác định từ nhịp tim nghỉ thật (không dùng số ngẫu nhiên)
            val restHRAvg = aggregateResponse?.get(RestingHeartRateRecord.BPM_AVG) ?: 0L
            val stress = estimateStrainFromRestingHr(restHRAvg)

            return@withContext HealthDataResult(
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
            return@withContext null
        }
    }

    suspend fun fetchHourlySteps(): List<HourlyStepsData> = withContext(Dispatchers.IO) {
        if (healthConnectClient == null || !hasReadPermission(StepsRecord::class)) return@withContext emptyList()
        try {
            val zone = ZonedDateTime.now().zone
            val startOfDay = ZonedDateTime.now().toLocalDate().atStartOfDay(zone).toInstant()
            val now = Instant.now()
            
            val response = healthConnectClient.aggregateGroupByDuration(
                AggregateGroupByDurationRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(startOfDay, now),
                    timeRangeSlicer = Duration.ofHours(1)
                )
            )

            response.map { bucket ->
                val steps = bucket.result[StepsRecord.COUNT_TOTAL] ?: 0L
                val hour = ZonedDateTime.ofInstant(bucket.startTime, zone).hour
                HourlyStepsData(hour, steps.toInt())
            }
        } catch (e: SecurityException) {
            emptyList()
        } catch (e: Exception) {
            if (e.cause is SecurityException) {
                emptyList()
            } else {
                Log.w("HealthManager", "Unable to fetch hourly steps: ${e.message}")
                emptyList()
            }
        }
    }

    suspend fun fetchHourlySPO2(): List<HourlySPO2Data> = withContext(Dispatchers.IO) {
        if (healthConnectClient == null || !hasReadPermission(OxygenSaturationRecord::class)) return@withContext emptyList()
        try {
            val zone = ZoneId.systemDefault()
            val endTime = Instant.now()
            val startTime = endTime.minus(24, ChronoUnit.HOURS)
            val records = healthConnectClient.readRecords(
                ReadRecordsRequest(
                    OxygenSaturationRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime)
                )
            ).records

            val byHourBucket = records.groupBy {
                ZonedDateTime.ofInstant(it.time, zone).truncatedTo(ChronoUnit.HOURS)
            }
            val startHour = ZonedDateTime.ofInstant(startTime, zone).truncatedTo(ChronoUnit.HOURS)
            val result = ArrayList<HourlySPO2Data>(24)
            for (i in 0 until 24) {
                val bucketTime = startHour.plusHours(i.toLong())
                val list = byHourBucket[bucketTime]
                val avgSPO2 = if (!list.isNullOrEmpty()) list.map { it.percentage.value }.average().toInt() else 0
                result.add(HourlySPO2Data(bucketTime.hour, avgSPO2))
            }
            result
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun fetchHourlyStress(): List<HourlyStressData> = withContext(Dispatchers.IO) {
        if (healthConnectClient == null || !hasReadPermission(RestingHeartRateRecord::class)) return@withContext emptyList()
        try {
            val zone = ZonedDateTime.now().zone
            val startTime = Instant.now().minus(24, ChronoUnit.HOURS)
            val endTime = Instant.now()
            val response = healthConnectClient.aggregateGroupByDuration(
                AggregateGroupByDurationRequest(
                    metrics = setOf(RestingHeartRateRecord.BPM_AVG),
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                    timeRangeSlicer = Duration.ofHours(1)
                )
            )

            response.map { bucket ->
                val hour = ZonedDateTime.ofInstant(bucket.startTime, zone).hour
                val restHR = bucket.result[RestingHeartRateRecord.BPM_AVG] ?: 0L
                val stress = estimateStrainFromRestingHr(restHR)
                HourlyStressData(hour, stress)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun fetchStepsByPeriod(startTime: LocalDateTime, endTime: LocalDateTime, period: Period): List<StatBucket> = withContext(Dispatchers.IO) {
        if (healthConnectClient == null || !hasReadPermission(StepsRecord::class)) return@withContext emptyList()
        try {
            val response = healthConnectClient.aggregateGroupByPeriod(
                AggregateGroupByPeriodRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                    timeRangeSlicer = period
                )
            )
            response.map { bucket ->
                val label = if (period == Period.ofMonths(1)) "${bucket.startTime.monthValue}/${bucket.startTime.year}" 
                            else "${bucket.startTime.dayOfMonth}/${bucket.startTime.monthValue}"
                StatBucket(label, (bucket.result[StepsRecord.COUNT_TOTAL] ?: 0L).toFloat())
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun fetchHeartRateByPeriod(startTime: LocalDateTime, endTime: LocalDateTime, period: Period): List<StatBucket> = withContext(Dispatchers.IO) {
        if (healthConnectClient == null || !hasReadPermission(HeartRateRecord::class)) return@withContext emptyList()
        try {
            val response = healthConnectClient.aggregateGroupByPeriod(
                AggregateGroupByPeriodRequest(
                    metrics = setOf(HeartRateRecord.BPM_AVG, HeartRateRecord.BPM_MAX, HeartRateRecord.BPM_MIN),
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                    timeRangeSlicer = period
                )
            )
            response.map { bucket ->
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
            emptyList()
        }
    }

    suspend fun fetchSPO2ByPeriod(startTime: LocalDateTime, endTime: LocalDateTime, period: Period): List<StatBucket> = withContext(Dispatchers.IO) {
        if (healthConnectClient == null || !hasReadPermission(OxygenSaturationRecord::class)) return@withContext emptyList()
        try {
            val zone = ZoneId.systemDefault()
            val startInstant = startTime.atZone(zone).toInstant()
            val endInstant = endTime.atZone(zone).toInstant()
            val records = healthConnectClient.readRecords(
                ReadRecordsRequest(
                    OxygenSaturationRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(startInstant, endInstant)
                )
            ).records

            val isMonthly = period == Period.ofMonths(1)
            val grouped = records.groupBy { rec ->
                val local = ZonedDateTime.ofInstant(rec.time, zone).toLocalDate()
                if (isMonthly) "${local.monthValue}/${local.year}" else "${local.dayOfMonth}/${local.monthValue}"
            }

            val buckets = mutableListOf<StatBucket>()
            var cursor = startTime
            while (cursor.isBefore(endTime)) {
                val label = if (isMonthly) "${cursor.monthValue}/${cursor.year}" else "${cursor.dayOfMonth}/${cursor.monthValue}"
                val list = grouped[label]
                val avg = if (!list.isNullOrEmpty()) list.map { it.percentage.value }.average().toFloat() else 0f
                buckets.add(StatBucket(label, avg))
                cursor = cursor.plus(period)
            }
            buckets
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun fetchStressByPeriod(startTime: LocalDateTime, endTime: LocalDateTime, period: Period): List<StatBucket> = withContext(Dispatchers.IO) {
        if (healthConnectClient == null || !hasReadPermission(RestingHeartRateRecord::class)) return@withContext emptyList()
        try {
            val response = healthConnectClient.aggregateGroupByPeriod(
                AggregateGroupByPeriodRequest(
                    metrics = setOf(RestingHeartRateRecord.BPM_AVG),
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                    timeRangeSlicer = period
                )
            )
            response.map { bucket ->
                val label = if (period == Period.ofMonths(1)) "${bucket.startTime.monthValue}/${bucket.startTime.year}" 
                            else "${bucket.startTime.dayOfMonth}/${bucket.startTime.monthValue}"
                val restHR = bucket.result[RestingHeartRateRecord.BPM_AVG] ?: 0L
                val stress = estimateStrainFromRestingHr(restHR).toFloat()
                StatBucket(label, stress)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private var cachedHourlyWeather: Map<Int, WeatherInfo> = emptyMap()

    fun getWeatherForHour(hour: Int): WeatherInfo {
        return cachedHourlyWeather[hour] ?: when {
            hour in 11..15 -> WeatherInfo(WeatherType.CLEAR, 32.0)
            hour in 18..22 -> WeatherInfo(WeatherType.DRIZZLE, 24.0)
            hour in 5..9 -> WeatherInfo(WeatherType.PARTLY_CLOUDY, 22.0)
            else -> WeatherInfo(WeatherType.OVERCAST, 27.0)
        }
    }

    suspend fun fetchCurrentWeather(): WeatherInfo {
        fetchRealWeather() // Cố gắng tải dữ liệu thực
        val hour = java.time.LocalTime.now().hour
        return getWeatherForHour(hour)
    }

    private suspend fun fetchRealWeather() {
        withContext(Dispatchers.IO) {
            var connection: java.net.HttpURLConnection? = null
            try {
                // Thiên thời phải khớp với chỗ Đạo Hữu đang đứng, nên ưu tiên GPS thật;
                // timezone=auto để chỉ số giờ trong mảng "hourly" trùng với giờ địa phương.
                val fix = LocationTrackingService.currentLocation.value
                val lat = fix?.latitude ?: FALLBACK_WEATHER_LAT
                val lng = fix?.longitude ?: FALLBACK_WEATHER_LNG
                val urlStr = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lng" +
                        "&hourly=temperature_2m,precipitation_probability,weathercode,windspeed_10m" +
                        "&timezone=auto"
                val url = java.net.URL(urlStr)
                connection = url.openConnection() as java.net.HttpURLConnection
                connection.requestMethod = "GET"
                connection.connectTimeout = 5000
                connection.readTimeout = 5000

                if (connection.responseCode == 200) {
                    val text = connection.inputStream.bufferedReader().use { it.readText() }
                    parseWeatherJson(text)
                }
            } catch (e: Exception) {
                Log.e("HealthManager", "Weather API Error: ${e.message}")
            } finally {
                runCatching { connection?.disconnect() }
            }
        }
    }

    private fun parseWeatherJson(json: String) {
        try {
            val hourly = org.json.JSONObject(json).optJSONObject("hourly") ?: return
            val temps = hourly.optJSONArray("temperature_2m") ?: return
            val codes = hourly.optJSONArray("weathercode") ?: return
            val precips = hourly.optJSONArray("precipitation_probability")
            val winds = hourly.optJSONArray("windspeed_10m")

            val hours = 24.coerceAtMost(temps.length()).coerceAtMost(codes.length())
            if (hours <= 0) return

            val hourlyMap = mutableMapOf<Int, WeatherInfo>()
            for (i in 0 until hours) {
                if (temps.isNull(i) || codes.isNull(i)) continue
                val temp = temps.optDouble(i, Double.NaN)
                if (!temp.isFinite()) continue
                val wind = if (winds != null && !winds.isNull(i)) winds.optDouble(i, 0.0) else 0.0
                val precip = if (precips != null && !precips.isNull(i)) precips.optInt(i, 0) else 0
                val code = codes.optInt(i, 0)
                hourlyMap[i] = WeatherInfo(
                    type = WeatherType.fromWmoCode(code, wind),
                    temp = temp,
                    windSpeedKmh = wind,
                    precipitationChance = precip
                )
            }
            if (hourlyMap.isNotEmpty()) {
                cachedHourlyWeather = hourlyMap
                Log.d("HealthManager", "Đã cập nhật thời tiết thực (${hourlyMap.size} giờ)")
            }
        } catch (e: Exception) {
            Log.e("HealthManager", "JSON Parse Error: ${e.message}")
        }
    }

    suspend fun fetchSleepByPeriod(startTime: LocalDateTime, endTime: LocalDateTime, period: Period): List<StatBucket> = withContext(Dispatchers.IO) {
        if (healthConnectClient == null || !hasReadPermission(SleepSessionRecord::class)) return@withContext emptyList()
        try {
            val response = healthConnectClient.aggregateGroupByPeriod(
                AggregateGroupByPeriodRequest(
                    metrics = setOf(SleepSessionRecord.SLEEP_DURATION_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                    timeRangeSlicer = period
                )
            )
            response.map { bucket ->
                val label = if (period == Period.ofMonths(1)) "${bucket.startTime.monthValue}/${bucket.startTime.year}" 
                            else "${bucket.startTime.dayOfMonth}/${bucket.startTime.monthValue}"
                StatBucket(label, (bucket.result[SleepSessionRecord.SLEEP_DURATION_TOTAL]?.toMinutes() ?: 0L).toFloat())
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun fetchHistoricalSummary(days: Int): HealthDataResult? = withContext(Dispatchers.IO) {
        if (healthConnectClient == null) return@withContext null
        try {
            val granted = getGrantedPermissionsSafe()
            val startTime = Instant.now().minus(days.toLong(), ChronoUnit.DAYS)
            val endTime = Instant.now()
            val timeRange = TimeRangeFilter.between(startTime, endTime)

            val aggregateMetrics = mutableSetOf<androidx.health.connect.client.aggregate.AggregateMetric<*>>()
            if (granted.contains(HealthPermission.getReadPermission(StepsRecord::class))) aggregateMetrics.add(StepsRecord.COUNT_TOTAL)
            if (granted.contains(HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class))) aggregateMetrics.add(TotalCaloriesBurnedRecord.ENERGY_TOTAL)
            if (granted.contains(HealthPermission.getReadPermission(DistanceRecord::class))) aggregateMetrics.add(DistanceRecord.DISTANCE_TOTAL)
            if (granted.contains(HealthPermission.getReadPermission(HeartRateRecord::class))) aggregateMetrics.add(HeartRateRecord.BPM_AVG)
            if (granted.contains(HealthPermission.getReadPermission(SleepSessionRecord::class))) aggregateMetrics.add(SleepSessionRecord.SLEEP_DURATION_TOTAL)
            if (aggregateMetrics.isEmpty()) return@withContext null

            val response = healthConnectClient.aggregate(
                AggregateRequest(metrics = aggregateMetrics, timeRangeFilter = timeRange)
            )

            val realSpo2 = if (granted.contains(HealthPermission.getReadPermission(OxygenSaturationRecord::class))) {
                healthConnectClient.readRecords(
                    ReadRecordsRequest(OxygenSaturationRecord::class, timeRangeFilter = timeRange)
                ).records.lastOrNull()?.percentage?.value?.toInt() ?: 0
            } else 0

            HealthDataResult(
                steps = response[StepsRecord.COUNT_TOTAL]?.toInt() ?: 0,
                calories = response[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories?.toFloat() ?: 0f,
                distance = response[DistanceRecord.DISTANCE_TOTAL]?.inMeters ?: 0.0,
                heartRate = response[HeartRateRecord.BPM_AVG]?.toInt() ?: 0,
                sleepDurationMinutes = response[SleepSessionRecord.SLEEP_DURATION_TOTAL]?.toMinutes()?.toInt() ?: 0,
                spo2 = realSpo2,
                elevation = 0.0,
                exerciseSessions = 0,
                maxSpeed = 0.0,
                activeMinutes = 0,
                heartRateHistory = emptyList(),
                sleepStages = emptyList()
            )
        } catch (e: Exception) {
            Log.e("HealthManager", "Error fetching historical data: ${e.message}")
            null
        }
    }

    companion object {
        /**
         * Ước tính chỉ số căng thẳng (10..95) từ nhịp tim nghỉ thật (BPM) một cách xác định,
         * thay cho giá trị ngẫu nhiên. Trả về 0 nếu không có dữ liệu nhịp tim nghỉ.
         */
        internal fun estimateStrainFromRestingHr(restHrBpm: Long): Int {
            if (restHrBpm <= 0L) return 0
            val normalized = ((restHrBpm - 50L).toFloat() / 50f).coerceIn(0f, 1f)
            return (10f + normalized * 85f).toInt()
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
