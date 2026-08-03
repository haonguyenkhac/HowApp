package com.example.howapp.data.map

import android.util.Log
import com.example.howapp.gdx.map.AreaWay
import com.example.howapp.gdx.map.BuildingWay
import com.example.howapp.gdx.map.GeoPointLite
import com.example.howapp.gdx.map.RoadClass
import com.example.howapp.gdx.map.RoadWay
import com.example.howapp.gdx.map.WorldMapData
import org.json.JSONObject

/**
 * Tải hình học đường/nước/cây xanh/công trình quanh Đạo Hữu từ Overpass API để dựng bản đồ 3D.
 *
 * Chọn Overpass vì **không cần API key** — đúng với nguyên tắc của project là không phụ thuộc
 * dịch vụ trả phí. Đánh đổi: Overpass giới hạn tần suất và có thể chậm vài giây, nên phải
 * cache theo ô lưới và tuyệt đối không gọi lại mỗi lần có fix GPS.
 *
 * Dùng `out geom;` để Overpass trả toạ độ từng đỉnh ngay trong way, khỏi phải tự giải
 * tham chiếu node — ít vòng gọi và ít mã hơn nhiều.
 */
object OverpassMapDataSource {

    private const val TAG = "OverpassMapData"

    /** Giới hạn số phần tử mỗi loại để không làm mesh phình quá khi ở khu trung tâm. */
    private const val MAX_ROADS = 900
    private const val MAX_BUILDINGS = 700
    private const val MAX_AREAS = 250

    /** Kết quả tải, mang theo nguyên nhân khi thất bại để hiện được cho người chơi. */
    sealed interface Outcome<out T> {
        data class Success<T>(val data: T) : Outcome<T>
        data class Error(val message: String) : Outcome<Nothing>
    }

    /**
     * Tải linh địa (POI) cho một ô lưới. Truy vấn riêng khỏi hình học vì hai thứ có nhịp sống
     * khác nhau: POI lưu vĩnh viễn xuống Room, còn hình học chỉ cần cho khung hình hiện tại.
     */
    suspend fun fetchPois(tileKey: String): Outcome<List<LinhDiaPoiEntity>> {
        val center = MapTileGrid.centerOf(tileKey)
            ?: return Outcome.Error("Mã ô bản đồ không hợp lệ: $tileKey")
        val (lat, lng) = center
        val query = buildPoiQuery(lat, lng, MapTileGrid.queryRadiusMeters())

        return when (val result = OverpassClient.query(query, "POI[$tileKey]")) {
            is OverpassClient.Result.Success ->
                runCatching { Outcome.Success(parsePois(result.body, tileKey)) }
                    .getOrElse {
                        Log.e(TAG, "Lỗi phân tích POI: ${it.message}")
                        Outcome.Error("Dữ liệu POI trả về không đọc được.")
                    }
            else -> Outcome.Error(OverpassClient.describe(result))
        }
    }

    /**
     * `center` thay vì `geom`: với POI ta chỉ cần một điểm. Trường học là một đa giác lớn nhưng
     * linh địa của nó chỉ cần một toạ độ để đặt tao ngộ, nên lấy tâm là đủ và nhẹ hơn nhiều.
     */
    private fun buildPoiQuery(lat: Double, lng: Double, radius: Int): String {
        val around = "around:$radius,$lat,$lng"
        return """
            [out:json][timeout:30];
            (
              nwr["amenity"~"^(place_of_worship|grave_yard|school|university|college|library|kindergarten|pharmacy|hospital|clinic|doctors|cafe|restaurant|bar|pub|fast_food|marketplace|fountain|monument)$"]($around);
              nwr["leisure"~"^(park|garden|nature_reserve|fitness_centre|sports_centre|pitch|stadium|track)$"]($around);
              nwr["historic"]($around);
              nwr["tourism"~"^(attraction|museum)$"]($around);
              nwr["natural"~"^(spring|water)$"]($around);
              nwr["shop"~"^(mall|supermarket)$"]($around);
              nwr["landuse"~"^(cemetery|forest)$"]($around);
            );
            out center tags;
        """.trimIndent()
    }

    private fun parsePois(json: String, tileKey: String): List<LinhDiaPoiEntity> {
        val elements = JSONObject(json).optJSONArray("elements") ?: return emptyList()
        val now = System.currentTimeMillis()
        val result = mutableListOf<LinhDiaPoiEntity>()
        val seen = HashSet<String>()

        for (i in 0 until elements.length()) {
            val element = elements.optJSONObject(i) ?: continue
            val tagsJson = element.optJSONObject("tags") ?: continue

            val tags = HashMap<String, String>(tagsJson.length())
            tagsJson.keys().forEach { key -> tags[key] = tagsJson.optString(key) }

            val siteType = LinhDiaType.fromOsmTags(tags) ?: continue

            // Node có lat/lon trực tiếp; way/relation trả về khối "center".
            val lat = if (element.has("lat")) element.optDouble("lat")
            else element.optJSONObject("center")?.optDouble("lat") ?: continue
            val lng = if (element.has("lon")) element.optDouble("lon")
            else element.optJSONObject("center")?.optDouble("lon") ?: continue
            if (lat == 0.0 && lng == 0.0) continue

            val osmId = "${element.optString("type", "node")}/${element.optLong("id")}"
            if (!seen.add(osmId)) continue

            result.add(
                LinhDiaPoiEntity(
                    osmId = osmId,
                    realName = tags["name"]?.takeIf { it.isNotBlank() },
                    siteType = siteType.name,
                    lat = lat,
                    lng = lng,
                    tileKey = tileKey,
                    discoveredAtEpochMillis = now
                )
            )
        }

        Log.d(TAG, "Ô $tileKey: phát hiện ${result.size} linh địa")
        return result
    }

    suspend fun fetch(lat: Double, lng: Double, radiusMeters: Int): Outcome<WorldMapData> {
        val query = buildQuery(lat, lng, radiusMeters)
        return when (val result = OverpassClient.query(query, "Geometry")) {
            is OverpassClient.Result.Success ->
                runCatching { Outcome.Success(parse(result.body, lat, lng, radiusMeters)) }
                    .getOrElse {
                        Log.e(TAG, "Lỗi phân tích hình học: ${it.message}")
                        Outcome.Error("Dữ liệu địa hình trả về không đọc được.")
                    }
            else -> Outcome.Error(OverpassClient.describe(result))
        }
    }

    private fun buildQuery(lat: Double, lng: Double, radius: Int): String {
        val around = "around:$radius,$lat,$lng"
        return """
            [out:json][timeout:30];
            (
              way["highway"]($around);
              way["building"]($around);
              way["natural"="water"]($around);
              way["waterway"="riverbank"]($around);
              way["leisure"~"^(park|garden|pitch)$"]($around);
              way["landuse"~"^(grass|forest|meadow)$"]($around);
            );
            out geom;
        """.trimIndent()
    }

    private fun parse(json: String, lat: Double, lng: Double, radius: Int): WorldMapData {
        val elements = JSONObject(json).optJSONArray("elements") ?: return WorldMapData(lat, lng, radius)

        val roads = mutableListOf<RoadWay>()
        val water = mutableListOf<AreaWay>()
        val greens = mutableListOf<AreaWay>()
        val buildings = mutableListOf<BuildingWay>()

        for (i in 0 until elements.length()) {
            val element = elements.optJSONObject(i) ?: continue
            val geometry = element.optJSONArray("geometry") ?: continue
            if (geometry.length() < 2) continue

            val points = ArrayList<GeoPointLite>(geometry.length())
            for (g in 0 until geometry.length()) {
                val node = geometry.optJSONObject(g) ?: continue
                points.add(GeoPointLite(node.optDouble("lat"), node.optDouble("lon")))
            }
            if (points.size < 2) continue

            val tags = element.optJSONObject("tags") ?: continue

            when {
                tags.has("building") && buildings.size < MAX_BUILDINGS ->
                    buildings.add(BuildingWay(points, parseHeight(tags)))

                tags.has("highway") && roads.size < MAX_ROADS ->
                    roads.add(RoadWay(points, RoadClass.fromOsmHighway(tags.optString("highway"))))

                (tags.optString("natural") == "water" || tags.has("waterway")) && water.size < MAX_AREAS ->
                    water.add(AreaWay(points))

                (tags.has("leisure") || tags.has("landuse")) && greens.size < MAX_AREAS ->
                    greens.add(AreaWay(points))
            }
        }

        Log.d(TAG, "Đã tải: ${roads.size} đường, ${buildings.size} công trình, ${water.size} mặt nước, ${greens.size} vùng xanh")
        return WorldMapData(lat, lng, radius, roads, water, greens, buildings)
    }

    /** OSM ghi chiều cao ở `height` (mét) hoặc `building:levels` (số tầng ≈ 3.2m/tầng). */
    private fun parseHeight(tags: JSONObject): Float? {
        tags.optString("height").takeIf { it.isNotBlank() }?.let { raw ->
            raw.filter { it.isDigit() || it == '.' }.toFloatOrNull()?.let { return it }
        }
        tags.optString("building:levels").takeIf { it.isNotBlank() }?.let { raw ->
            raw.filter { it.isDigit() || it == '.' }.toFloatOrNull()?.let { return it * 3.2f }
        }
        return null
    }
}
