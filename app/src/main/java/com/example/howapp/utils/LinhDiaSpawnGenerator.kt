package com.example.howapp.utils

import com.example.howapp.data.map.EncounterType
import com.example.howapp.data.map.LinhDiaPoiEntity
import com.example.howapp.data.map.LinhDiaType
import com.example.howapp.data.map.MonsterCatalog
import com.example.howapp.data.map.MonsterDefinition
import com.example.howapp.data.map.Rarity
import kotlin.random.Random

/**
 * Sinh tao ngộ **neo vào địa điểm thật**, chạy song song với [SpawnGenerator] (spawn nền theo
 * ô lưới 200m).
 *
 * Vì sao cần hai nguồn thay vì thay thế: đó là mô hình của Pokémon GO, và nó giải quyết hai
 * nhu cầu khác nhau. Spawn nền bảo đảm đi đâu cũng có việc làm, kể cả vùng OSM chưa ai đóng
 * góp dữ liệu. Spawn theo linh địa mới tạo ra **lý do đi tới một chỗ cụ thể** — chùa cho ra
 * bí cảnh, nghĩa trang cho ra yêu thú mạnh, công viên cho ra linh thú.
 *
 * Vẫn tất định theo (osmId, timeBucket): cùng một linh địa trong cùng một mốc 30 phút luôn cho
 * cùng một tao ngộ, nên hai người chơi cạnh nhau thấy giống nhau và đóng app mở lại không bị đổi.
 */
object LinhDiaSpawnGenerator {

    /** Tao ngộ đặt lệch khỏi tâm linh địa tối đa bấy nhiêu mét, cho khỏi trùng đúng một điểm. */
    private const val JITTER_METERS = 22.0
    private const val METERS_PER_DEGREE_LAT = 110_540.0

    data class LinhDiaSpawn(
        val spawnId: String,
        val monsterDefId: String,
        val lat: Double,
        val lng: Double,
        val poiOsmId: String,
        val linhDiaType: LinhDiaType
    )

    fun generateFor(poi: LinhDiaPoiEntity, timeBucket: Long): LinhDiaSpawn? {
        val type = poi.type ?: return null
        val rng = Random(seedFor(poi.osmId, timeBucket))

        // Linh địa không phải lúc nào cũng có tao ngộ — nếu luôn có thì bản đồ thành đặc kín
        // và mất hẳn cảm giác "bắt gặp cơ duyên".
        if (rng.nextFloat() > appearanceChance(type)) return null

        val monster = pickMonster(type, rng) ?: return null
        val jitterLat = (rng.nextDouble() - 0.5) * 2 * (JITTER_METERS / METERS_PER_DEGREE_LAT)
        val jitterLng = (rng.nextDouble() - 0.5) * 2 * (JITTER_METERS / METERS_PER_DEGREE_LAT)

        return LinhDiaSpawn(
            spawnId = "poi_${poi.osmId.replace('/', '_')}_$timeBucket",
            monsterDefId = monster.id,
            lat = poi.lat + jitterLat,
            lng = poi.lng + jitterLng,
            poiOsmId = poi.osmId,
            linhDiaType = type
        )
    }

    /** Linh địa càng quý (rarityBonus cao) càng ít khi trống. */
    private fun appearanceChance(type: LinhDiaType): Float =
        (0.35f + (type.rarityBonus - 1f) * 0.9f).coerceIn(0.3f, 0.8f)

    /**
     * Chọn yêu thú/linh thú theo linh địa: phần lớn lấy đúng loại tao ngộ mà linh địa ưu tiên,
     * còn lại rơi vào loại khác để không đoán trước được hoàn toàn.
     */
    private fun pickMonster(type: LinhDiaType, rng: Random): MonsterDefinition? {
        val encounter = if (rng.nextFloat() < 0.75f) {
            type.favoredEncounter
        } else {
            EncounterType.entries[rng.nextInt(EncounterType.entries.size)]
        }

        val pool = MonsterCatalog.weightedPoolFor(encounter).ifEmpty { return null }

        // rarityBonus đẩy lựa chọn về phía đuôi hiếm của danh sách đã sắp theo độ hiếm.
        val sorted = pool.sortedBy { rarityRank(it.rarity) }
        val skew = (type.rarityBonus - 1f).coerceIn(0f, 0.6f)
        val roll = rng.nextFloat().let { it * (1f - skew) + skew }
        val index = (roll * sorted.size).toInt().coerceIn(0, sorted.size - 1)
        return sorted[index]
    }

    private fun rarityRank(rarity: Rarity): Int = when (rarity) {
        Rarity.COMMON -> 0
        Rarity.UNCOMMON -> 1
        Rarity.RARE -> 2
        Rarity.EPIC -> 3
        Rarity.LEGENDARY -> 4
    }

    private fun seedFor(osmId: String, timeBucket: Long): Long {
        var hash = 1125899906842597L
        osmId.forEach { hash = hash * 31 + it.code }
        return hash xor (timeBucket * 0x9E3779B97F4A7C15uL.toLong())
    }
}
