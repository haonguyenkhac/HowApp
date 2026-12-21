package com.example.howapp.utils

import java.time.LocalDate

/**
 * Tính chuỗi ngày tu luyện (streak) chỉ từ dữ liệu Health Connect thật:
 * đạt mục tiêu ngày khi >= 3.000 bước hoặc ngủ >= 7 giờ (420 phút).
 */
object DailyStreakHelper {
    const val DAILY_STEP_GOAL = 3000
    const val DAILY_SLEEP_GOAL_MINUTES = 420

    data class StreakResult(
        val streakDays: Int,
        val lastQualifiedDate: String,
        val goalMetToday: Boolean
    )

    fun evaluate(
        previousStreak: Int,
        lastQualifiedDate: String,
        todayDate: String,
        stepsToday: Int,
        sleepMinutesToday: Int
    ): StreakResult {
        val metToday = stepsToday >= DAILY_STEP_GOAL || sleepMinutesToday >= DAILY_SLEEP_GOAL_MINUTES
        val prev = previousStreak.coerceAtLeast(0)
        if (!metToday) {
            val stillAlive = lastQualifiedDate == todayDate || isYesterday(lastQualifiedDate, todayDate)
            return StreakResult(
                streakDays = if (stillAlive) prev else 0,
                lastQualifiedDate = lastQualifiedDate,
                goalMetToday = lastQualifiedDate == todayDate
            )
        }
        if (lastQualifiedDate == todayDate) {
            return StreakResult(
                streakDays = prev.coerceAtLeast(1),
                lastQualifiedDate = todayDate,
                goalMetToday = true
            )
        }
        val nextStreak = if (isYesterday(lastQualifiedDate, todayDate)) prev + 1 else 1
        return StreakResult(
            streakDays = nextStreak,
            lastQualifiedDate = todayDate,
            goalMetToday = true
        )
    }

    private fun isYesterday(candidate: String, today: String): Boolean {
        if (candidate.isBlank() || today.isBlank()) return false
        return runCatching {
            LocalDate.parse(candidate).plusDays(1) == LocalDate.parse(today)
        }.getOrDefault(false)
    }
}
