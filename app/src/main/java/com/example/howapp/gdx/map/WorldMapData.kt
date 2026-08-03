package com.example.howapp.gdx.map

/** Một điểm trong hình học OSM, giữ nguyên toạ độ địa lý cho tới lúc dựng mesh. */
data class GeoPointLite(val lat: Double, val lng: Double)

/** Loại đường, quyết định bề rộng dải và độ sáng khi vẽ. */
enum class RoadClass(val widthMeters: Float, val glow: Float) {
    /** Đại lộ — Long Mạch chính, sáng nhất. */
    TRUNK(11f, 1.0f),
    /** Đường chính — mạch linh khí lớn. */
    PRIMARY(8.5f, 0.85f),
    /** Đường phụ. */
    SECONDARY(6.5f, 0.7f),
    /** Đường nhỏ, hẻm. */
    MINOR(4.5f, 0.55f),
    /** Đường đi bộ — mạch nhỏ, mờ nhất. */
    FOOTWAY(2.5f, 0.4f);

    companion object {
        fun fromOsmHighway(value: String?): RoadClass = when (value) {
            "motorway", "trunk", "motorway_link", "trunk_link" -> TRUNK
            "primary", "primary_link" -> PRIMARY
            "secondary", "tertiary", "secondary_link", "tertiary_link" -> SECONDARY
            "residential", "unclassified", "service", "living_street" -> MINOR
            "footway", "path", "pedestrian", "steps", "cycleway", "track" -> FOOTWAY
            else -> MINOR
        }
    }
}

data class RoadWay(val points: List<GeoPointLite>, val roadClass: RoadClass)

/** Vùng đa giác: mặt nước (Linh Tuyền) hoặc cây xanh (Linh Mộc Lâm). */
data class AreaWay(val points: List<GeoPointLite>)

/**
 * Công trình sẽ được đùn khối thành "tiên môn kiến trúc". [heightMeters] lấy từ tag OSM
 * `height` hoặc `building:levels`; thiếu cả hai thì đoán theo diện tích ở chỗ dựng mesh.
 */
data class BuildingWay(val points: List<GeoPointLite>, val heightMeters: Float?)

/**
 * Toàn bộ hình học quanh Đạo Hữu, đã tải xong và sẵn sàng dựng mesh.
 * [centerLat]/[centerLng] là tâm lúc tải, dùng để biết khi nào cần tải lại.
 */
data class WorldMapData(
    val centerLat: Double,
    val centerLng: Double,
    val radiusMeters: Int,
    val roads: List<RoadWay> = emptyList(),
    val water: List<AreaWay> = emptyList(),
    val greens: List<AreaWay> = emptyList(),
    val buildings: List<BuildingWay> = emptyList()
) {
    val isEmpty: Boolean
        get() = roads.isEmpty() && water.isEmpty() && greens.isEmpty() && buildings.isEmpty()

    companion object {
        val EMPTY = WorldMapData(0.0, 0.0, 0)
    }
}
