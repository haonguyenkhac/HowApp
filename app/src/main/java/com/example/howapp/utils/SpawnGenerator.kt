package com.example.howapp.utils

import com.example.howapp.data.map.EncounterType
import com.example.howapp.data.map.MonsterCatalog
import kotlin.math.floor
import kotlin.random.Random

/**
 * Deterministic, client-only spawn generation: the same (cell, timeBucket) always
 * produces the same candidate list, so spawns don't jitter on every GPS update but
 * do rotate on a fixed cadence (like Pokemon Go's spawn refresh).
 */
object SpawnGenerator {
    private const val GRID_CELL_SIZE_DEG = 0.002 // ~200m per cell at mid-latitudes
    private const val TIME_BUCKET_MILLIS = 30L * 60L * 1000L // 30-min rotation
    private const val CELL_RADIUS = 1 // scan a 3x3 grid of cells around the player

    data class CellId(val cellLat: Int, val cellLng: Int)

    data class SpawnSeed(
        val spawnId: String,
        val monsterDefId: String,
        val lat: Double,
        val lng: Double,
        val type: EncounterType
    )

    fun cellIdFor(lat: Double, lng: Double): CellId =
        CellId(floor(lat / GRID_CELL_SIZE_DEG).toInt(), floor(lng / GRID_CELL_SIZE_DEG).toInt())

    fun timeBucketFor(nowMillis: Long): Long = nowMillis / TIME_BUCKET_MILLIS

    fun bucketEndMillis(timeBucket: Long): Long = (timeBucket + 1) * TIME_BUCKET_MILLIS

    fun neighborCells(center: CellId): List<CellId> {
        val cells = mutableListOf<CellId>()
        for (dLat in -CELL_RADIUS..CELL_RADIUS) {
            for (dLng in -CELL_RADIUS..CELL_RADIUS) {
                cells.add(CellId(center.cellLat + dLat, center.cellLng + dLng))
            }
        }
        return cells
    }

    fun generateCandidates(cell: CellId, timeBucket: Long): List<SpawnSeed> {
        val rng = Random(seedFor(cell, timeBucket))
        val count = rng.nextInt(1, 4) // 1..3 spawns per cell per bucket
        return (0 until count).map { slot ->
            val type = pickEncounterType(rng)
            val pool = MonsterCatalog.weightedPoolFor(type)
            val monster = pool[rng.nextInt(pool.size)]
            val jitterLat = (rng.nextDouble() - 0.5) * GRID_CELL_SIZE_DEG
            val jitterLng = (rng.nextDouble() - 0.5) * GRID_CELL_SIZE_DEG
            SpawnSeed(
                spawnId = "${cell.cellLat}_${cell.cellLng}_${timeBucket}_$slot",
                monsterDefId = monster.id,
                lat = cell.cellLat * GRID_CELL_SIZE_DEG + jitterLat,
                lng = cell.cellLng * GRID_CELL_SIZE_DEG + jitterLng,
                type = type
            )
        }
    }

    private fun pickEncounterType(rng: Random): EncounterType {
        // Mostly common creatures, rare lore/hidden-realm encounters.
        val roll = rng.nextInt(100)
        return when {
            roll < 55 -> EncounterType.YEU_THU
            roll < 85 -> EncounterType.LINH_THU
            roll < 95 -> EncounterType.KY_NGO
            else -> EncounterType.BI_CANH
        }
    }

    private fun seedFor(cell: CellId, timeBucket: Long): Long =
        (cell.cellLat.toLong() * 73856093L) xor (cell.cellLng.toLong() * 19349663L) xor (timeBucket * 83492791L)
}
