package com.example.howapp.data.map

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlin.math.floor

/**
 * Một linh địa đã phát hiện, lưu bền vào máy.
 *
 * Lưu xuống Room thay vì giữ trong bộ nhớ vì hai lý do thực dụng: Overpass giới hạn tần suất
 * nên không thể gọi lại mỗi lần mở app, và người chơi thường quay lại đúng những chỗ cũ
 * (nhà, chỗ làm, công viên gần nhà) — nên cache đúng những vùng đó là đủ dùng offline.
 */
@Entity(tableName = "linh_dia_poi")
data class LinhDiaPoiEntity(
    /** Định danh OSM dạng "node/123" hoặc "way/456" — chống trùng khi các tile chồng nhau. */
    @PrimaryKey val osmId: String,
    /** Tên thật ngoài đời, null nếu OSM không ghi. */
    val realName: String?,
    val siteType: String,
    val lat: Double,
    val lng: Double,
    val tileKey: String,
    val discoveredAtEpochMillis: Long
) {
    val type: LinhDiaType?
        get() = runCatching { LinhDiaType.valueOf(siteType) }.getOrNull()
}

/** Ghi nhận một ô đã tải, để biết vùng nào cần gọi mạng và vùng nào đã có sẵn. */
@Entity(tableName = "map_tile_state")
data class MapTileEntity(
    @PrimaryKey val tileKey: String,
    val fetchedAtEpochMillis: Long,
    val poiCount: Int
)

/**
 * Chia thế giới thành ô cố định thay vì tải theo bán kính quanh vị trí hiện tại.
 *
 * Đây chính là mô hình tile mà Pokémon GO dùng, và là điều bản trước còn thiếu: tải theo bán
 * kính nghĩa là mỗi lần dịch chuyển lại tải chồng lấn và không bao giờ tái dùng được kết quả cũ.
 * Còn ô cố định thì một ô đã tải là xong vĩnh viễn.
 *
 * 0.006° ≈ 660m theo vĩ độ. Đủ lớn để một chuyến gọi Overpass là đáng, đủ nhỏ để không tải
 * quá nhiều thứ người chơi sẽ không bao giờ đi tới.
 */
object MapTileGrid {
    const val TILE_SIZE_DEG = 0.006

    fun keyFor(lat: Double, lng: Double): String {
        val tx = floor(lat / TILE_SIZE_DEG).toInt()
        val ty = floor(lng / TILE_SIZE_DEG).toInt()
        return "$tx:$ty"
    }

    fun centerOf(tileKey: String): Pair<Double, Double>? {
        val parts = tileKey.split(":")
        if (parts.size != 2) return null
        val tx = parts[0].toIntOrNull() ?: return null
        val ty = parts[1].toIntOrNull() ?: return null
        return (tx + 0.5) * TILE_SIZE_DEG to (ty + 0.5) * TILE_SIZE_DEG
    }

    /** Ô hiện tại cộng 8 ô lân cận — tải trước để đi sang ô kế bên không bị trống. */
    fun keysAround(lat: Double, lng: Double): List<String> {
        val tx = floor(lat / TILE_SIZE_DEG).toInt()
        val ty = floor(lng / TILE_SIZE_DEG).toInt()
        return buildList {
            for (dx in -1..1) for (dy in -1..1) add("${tx + dx}:${ty + dy}")
        }
    }

    /** Bán kính cần truy vấn để phủ trọn một ô (nửa đường chéo), cộng chút biên. */
    fun queryRadiusMeters(): Int = 560
}
