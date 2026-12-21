package com.example.howapp

import com.example.howapp.utils.DailyStreakHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyStreakHelperTest {

    @Test
    fun evaluatesConsecutiveSameDaySleepAndResetAccurately() {
        val first = DailyStreakHelper.evaluate(
            previousStreak = 0,
            lastQualifiedDate = "",
            todayDate = "2026-12-10",
            stepsToday = 3500,
            sleepMinutesToday = 300
        )
        assertEquals(1, first.streakDays)
        assertEquals("2026-12-10", first.lastQualifiedDate)
        assertTrue(first.goalMetToday)

        val sameDay = DailyStreakHelper.evaluate(
            previousStreak = 1,
            lastQualifiedDate = "2026-12-10",
            todayDate = "2026-12-10",
            stepsToday = 4200,
            sleepMinutesToday = 300
        )
        assertEquals(1, sameDay.streakDays)

        val nextDaySleepOnly = DailyStreakHelper.evaluate(
            previousStreak = 1,
            lastQualifiedDate = "2026-12-10",
            todayDate = "2026-12-11",
            stepsToday = 500,
            sleepMinutesToday = 430
        )
        assertEquals(2, nextDaySleepOnly.streakDays)
        assertTrue(nextDaySleepOnly.goalMetToday)

        val missedDayPending = DailyStreakHelper.evaluate(
            previousStreak = 2,
            lastQualifiedDate = "2026-12-11",
            todayDate = "2026-12-12",
            stepsToday = 800,
            sleepMinutesToday = 200
        )
        assertEquals(2, missedDayPending.streakDays)
        assertFalse(missedDayPending.goalMetToday)

        val broken = DailyStreakHelper.evaluate(
            previousStreak = 2,
            lastQualifiedDate = "2026-12-11",
            todayDate = "2026-12-13",
            stepsToday = 800,
            sleepMinutesToday = 200
        )
        assertEquals(0, broken.streakDays)
        assertFalse(broken.goalMetToday)
    }
}
