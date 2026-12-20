package com.example.howapp

import com.example.howapp.data.HealthManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthManagerStrainTest {

    @Test
    fun returnsZeroWhenRestingHrMissing() {
        assertEquals(0, HealthManager.estimateStrainFromRestingHr(0L))
        assertEquals(0, HealthManager.estimateStrainFromRestingHr(-10L))
    }

    @Test
    fun estimateIsDeterministicAndMonotonic() {
        val low1 = HealthManager.estimateStrainFromRestingHr(55L)
        val low2 = HealthManager.estimateStrainFromRestingHr(55L)
        val mid = HealthManager.estimateStrainFromRestingHr(75L)
        val high = HealthManager.estimateStrainFromRestingHr(95L)

        assertEquals(low1, low2)
        assertTrue(low1 in 10..95)
        assertTrue(low1 < mid)
        assertTrue(mid < high)
        assertEquals(95, HealthManager.estimateStrainFromRestingHr(120L))
        assertEquals(10, HealthManager.estimateStrainFromRestingHr(42L))
    }
}
