package com.example.howapp.data

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class SyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        Log.d("SyncWorker", "Bắt đầu đồng bộ dữ liệu tu luyện ngầm...")

        val healthConnectStatus = HealthConnectClient.getSdkStatus(applicationContext)
        if (healthConnectStatus != HealthConnectClient.SDK_AVAILABLE) {
            Log.w("SyncWorker", "Health Connect không khả dụng")
            return Result.success()
        }

        val healthConnectClient = HealthConnectClient.getOrCreate(applicationContext)
        val healthManager = HealthManager(healthConnectClient)
        
        val result = try {
            healthManager.fetchHealthData()
        } catch (e: Exception) {
            Log.e("SyncWorker", "Lỗi khi đọc dữ liệu chạy ngầm trên Android 14+: ${e.message}")
            // Trên Android 14, nếu thiếu quyền background read sẽ quăng SecurityException
            null
        }

        if (result != null) {
            val sharedPrefs = applicationContext.getSharedPreferences("CultivationPrefs", Context.MODE_PRIVATE)
            with(sharedPrefs.edit()) {
                putInt("steps", result.steps)
                putFloat("calories", result.calories)
                putInt("heartRate", result.heartRate)
                putInt("totalExp", result.steps) // Giả định EXP tính theo bước chân
                
                // Lưu thêm các trường mới
                putInt("REAL_STEPS", result.steps)
                putInt("REAL_HR", result.heartRate)
                putFloat("REAL_CALORIES", result.calories)
                putInt("REAL_SPO2", result.spo2)
                putFloat("REAL_DISTANCE", result.distance.toFloat())
                putFloat("REAL_ELEVATION", result.elevation.toFloat())
                putInt("REAL_SLEEP", result.sleepDurationMinutes)
                putInt("REAL_EXERCISE", result.exerciseSessions)
                putFloat("REAL_SPEED", result.maxSpeed.toFloat())
                
                apply()
            }
            Log.d("SyncWorker", "Đồng bộ thành công: ${result.steps} bước, ${result.distance}m")
        } else {
            Log.w("SyncWorker", "Không lấy được dữ liệu từ Health Connect")
        }

        return Result.success()
    }
}
