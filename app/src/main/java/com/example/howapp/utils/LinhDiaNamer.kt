package com.example.howapp.utils

import kotlin.math.floor
import kotlin.random.Random

/**
 * Deterministic Xianxia-flavored region name per larger grid cell (~1km, distinct
 * from SpawnGenerator's ~200m spawn cell) — same location always yields the same
 * "Linh Địa" name, like a persistent world map region.
 */
object LinhDiaNamer {
    private const val REGION_CELL_SIZE_DEG = 0.01 // ~1km per region cell

    private val PREFIXES = listOf(
        "Cổ Phong", "Vạn Bách", "U Mộc", "Liệt Diễm", "Bích Vân",
        "Hắc Thạch", "Thanh Trúc", "Huyền Băng", "Xích Viêm", "Bạch Vụ"
    )
    private val SUFFIXES = listOf(
        "Lâm", "Sơn", "Cốc", "Đốc", "Nguyên", "Trạch", "Đàm", "Uyên"
    )

    fun nameFor(lat: Double, lng: Double): String {
        val cellLat = floor(lat / REGION_CELL_SIZE_DEG).toInt()
        val cellLng = floor(lng / REGION_CELL_SIZE_DEG).toInt()
        val seed = (cellLat.toLong() * 41143479L) xor (cellLng.toLong() * 66430013L)
        val rng = Random(seed)
        val prefix = PREFIXES[rng.nextInt(PREFIXES.size)]
        val suffix = SUFFIXES[rng.nextInt(SUFFIXES.size)]
        return "$prefix $suffix"
    }
}
