package com.example.howapp

import com.example.howapp.data.GnaviNavigationTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GnaviNavigationTrackerTest {

    @Test
    fun relativeDirectionsUseCrispBmpArrows() {
        assertEquals("↑", GnaviNavigationTracker.relativeDirectionFor(0f).first)
        assertEquals("↗", GnaviNavigationTracker.relativeDirectionFor(45f).first)
        assertEquals("→", GnaviNavigationTracker.relativeDirectionFor(90f).first)
        assertEquals("↘", GnaviNavigationTracker.relativeDirectionFor(135f).first)
        assertEquals("↓", GnaviNavigationTracker.relativeDirectionFor(180f).first)
        assertEquals("↙", GnaviNavigationTracker.relativeDirectionFor(-135f).first)
        assertEquals("←", GnaviNavigationTracker.relativeDirectionFor(-90f).first)
        assertEquals("↖", GnaviNavigationTracker.relativeDirectionFor(-45f).first)
    }

    @Test
    fun cardinalDirectionsUseCrispBmpArrows() {
        assertEquals("↑", GnaviNavigationTracker.cardinalDirectionFor(0f).first)
        assertEquals("↑", GnaviNavigationTracker.cardinalDirectionFor(350f).first)
        assertEquals("↗", GnaviNavigationTracker.cardinalDirectionFor(45f).first)
        assertEquals("→", GnaviNavigationTracker.cardinalDirectionFor(90f).first)
        assertEquals("↘", GnaviNavigationTracker.cardinalDirectionFor(135f).first)
        assertEquals("↓", GnaviNavigationTracker.cardinalDirectionFor(180f).first)
        assertEquals("↙", GnaviNavigationTracker.cardinalDirectionFor(225f).first)
        assertEquals("←", GnaviNavigationTracker.cardinalDirectionFor(270f).first)
        assertEquals("↖", GnaviNavigationTracker.cardinalDirectionFor(315f).first)
    }

    @Test
    fun evaluatePushVibratesOnCloserMilestoneAndThrottlesSmallUpdates() {
        val base = GnaviNavigationTracker.NavUpdate(
            targetId = "poi_1",
            targetName = "Linh Tuyền",
            targetEmoji = "⛩",
            distanceMeters = 120,
            arrow = "↑",
            directionLabel = "Đi thẳng",
            etaMinutes = 2,
            milestone = GnaviNavigationTracker.MilestoneTier.FAR
        )
        assertEquals(true to true, GnaviNavigationTracker.evaluatePush(null, base, 1_000L))

        val prev = GnaviNavigationTracker.LastPushSnapshot(
            targetId = base.targetId,
            distanceMeters = base.distanceMeters,
            arrow = base.arrow,
            milestone = base.milestone,
            timestampMs = 1_000L
        )
        val tinyMove = base.copy(distanceMeters = 115)
        val (pushTiny, vibeTiny) = GnaviNavigationTracker.evaluatePush(prev, tinyMove, 2_000L)
        assertFalse(pushTiny)
        assertFalse(vibeTiny)

        val approaching = base.copy(
            distanceMeters = 80,
            milestone = GnaviNavigationTracker.MilestoneTier.APPROACHING
        )
        val (pushMilestone, vibeMilestone) = GnaviNavigationTracker.evaluatePush(prev, approaching, 3_000L)
        assertTrue(pushMilestone)
        assertTrue(vibeMilestone)
    }

    @Test
    fun adaptiveDistanceTiersThrottleFarAndPrioritizeNear() {
        val farPrev = GnaviNavigationTracker.LastPushSnapshot(
            targetId = "poi_2",
            distanceMeters = 200,
            arrow = "↑",
            milestone = GnaviNavigationTracker.MilestoneTier.FAR,
            timestampMs = 10_000L
        )
        val farUpdate = GnaviNavigationTracker.NavUpdate(
            targetId = "poi_2",
            targetName = "Cổ Thụ",
            targetEmoji = "⛩",
            distanceMeters = 180,
            arrow = "↑",
            directionLabel = "Đi thẳng",
            etaMinutes = 3,
            milestone = GnaviNavigationTracker.MilestoneTier.FAR
        )
        assertEquals(false to false, GnaviNavigationTracker.evaluatePush(farPrev, farUpdate, 15_000L))
        assertEquals(
            true to false,
            GnaviNavigationTracker.evaluatePush(farPrev, farUpdate.copy(distanceMeters = 175), 22_000L)
        )

        val nearPrev = farPrev.copy(
            distanceMeters = 35,
            milestone = GnaviNavigationTracker.MilestoneTier.NEAR
        )
        val nearUpdate = farUpdate.copy(
            distanceMeters = 27,
            milestone = GnaviNavigationTracker.MilestoneTier.NEAR
        )
        assertEquals(true to false, GnaviNavigationTracker.evaluatePush(nearPrev, nearUpdate, 14_000L))
    }
}
