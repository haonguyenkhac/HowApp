package com.example.howapp.data.map

import com.example.howapp.data.QiType

/**
 * Địa điểm thật ngoài đời hoá thành linh địa tu tiên.
 *
 * Đây là mảnh ghép mà cả GDD hứa nhưng code chưa có: trước đó tên linh địa sinh từ hash toạ
 * độ, nên trường học, chùa và bãi đỗ xe đều như nhau. Bảng dưới đây mới là thứ khiến "mọi địa
 * điểm ngoài đời đều có thể trở thành cơ duyên" thành sự thật — và cũng là lý do người chơi có
 * động cơ đi tới một chỗ *cụ thể* thay vì đi lòng vòng cho đủ bước.
 *
 * Mỗi loại quyết định ba thứ: linh khí toả ra, loại tao ngộ hay xuất hiện, và mức độ hiếm.
 */
enum class LinhDiaType(
    val displayName: String,
    val emoji: String,
    val loreText: String,
    val qi: QiType,
    /** Loại tao ngộ mà linh địa này ưu tiên sinh ra. */
    val favoredEncounter: EncounterType,
    /** Nhân vào độ hiếm: >1 nghĩa là dễ ra vật phẩm/linh thú tốt hơn. */
    val rarityBonus: Float,
    /** Nhân vào EXP khi tu luyện trong phạm vi linh địa. */
    val cultivationBonus: Float
) {
    THU_VIEN_TIEN_CO(
        "Thư Viện Tiên Cổ", "📜",
        "Nơi tri thức tích tụ ngàn năm, thần thức người tu hành được khai mở.",
        QiType.METAL, EncounterType.KY_NGO, rarityBonus = 1.15f, cultivationBonus = 1.20f
    ),
    THIEN_CUNG(
        "Thiên Cung", "⛩️",
        "Hương khói tụ lại thành khí vận, nơi tiên nhân từng giáng thế.",
        QiType.CHAOS, EncounterType.BI_CANH, rarityBonus = 1.45f, cultivationBonus = 1.30f
    ),
    MA_VUC(
        "Ma Vực", "💀",
        "Âm khí nồng đặc, yêu ma lộng hành, nhưng cũng là nơi ma đạo tăng tiến nhanh nhất.",
        QiType.CHAOS, EncounterType.YEU_THU, rarityBonus = 1.40f, cultivationBonus = 1.25f
    ),
    LINH_TUYEN(
        "Linh Tuyền", "💧",
        "Mạch nước ngầm dẫn linh khí từ lòng đất, tẩy rửa trọc khí trong người.",
        QiType.WATER, EncounterType.LINH_THU, rarityBonus = 1.25f, cultivationBonus = 1.15f
    ),
    PHUC_DIA(
        "Phúc Địa", "🌳",
        "Cây cối tươi tốt, mộc khí dồi dào, linh thú thích tụ tập nơi đây.",
        QiType.WOOD, EncounterType.LINH_THU, rarityBonus = 1.10f, cultivationBonus = 1.10f
    ),
    LUYEN_KHI_TRUONG(
        "Luyện Khí Trường", "⚔️",
        "Nơi thân thể được tôi luyện, thể tu tại đây một ngày bằng người khác ba ngày.",
        QiType.FIRE, EncounterType.YEU_THU, rarityBonus = 1.05f, cultivationBonus = 1.35f
    ),
    DAN_PHONG(
        "Đan Phòng", "⚗️",
        "Mùi dược liệu thoang thoảng, nơi luyện đan sư tụ hội.",
        QiType.WOOD, EncounterType.KY_NGO, rarityBonus = 1.30f, cultivationBonus = 1.05f
    ),
    TU_TIEN_QUAN(
        "Tụ Tiên Quán", "🍶",
        "Tửu quán nơi tán tu trao đổi tin tức, đôi khi lộ ra cơ duyên bất ngờ.",
        QiType.EARTH, EncounterType.KY_NGO, rarityBonus = 1.10f, cultivationBonus = 1.0f
    ),
    CO_DI_TICH(
        "Cổ Di Tích", "🏯",
        "Dấu tích tiền nhân còn sót lại, ẩn chứa truyền thừa thất lạc.",
        QiType.EARTH, EncounterType.BI_CANH, rarityBonus = 1.50f, cultivationBonus = 1.15f
    ),
    THUONG_HOI(
        "Thương Hội", "💰",
        "Nơi tài vật lưu chuyển, linh thạch dễ tìm hơn chỗ khác.",
        QiType.METAL, EncounterType.KY_NGO, rarityBonus = 1.0f, cultivationBonus = 1.0f
    );

    companion object {
        /**
         * Suy loại linh địa từ thẻ OSM. Trả về null nếu địa điểm không đáng thành linh địa —
         * phần lớn node trong OSM là thùng rác, cột đèn, biển báo, không nên biến thành cơ duyên.
         *
         * Thứ tự kiểm tra có ý nghĩa: thẻ đặc trưng nhất xét trước, để một ngôi chùa trong công
         * viên ra Thiên Cung chứ không ra Phúc Địa.
         */
        fun fromOsmTags(tags: Map<String, String>): LinhDiaType? {
            val amenity = tags["amenity"]
            val leisure = tags["leisure"]
            val historic = tags["historic"]
            val tourism = tags["tourism"]
            val natural = tags["natural"]
            val shop = tags["shop"]
            val landuse = tags["landuse"]

            return when {
                amenity == "place_of_worship" -> THIEN_CUNG
                amenity == "grave_yard" || landuse == "cemetery" -> MA_VUC

                historic != null || tourism == "attraction" || tourism == "museum" ||
                    amenity == "monument" -> CO_DI_TICH

                amenity in setOf("school", "university", "college", "library", "kindergarten") ->
                    THU_VIEN_TIEN_CO

                amenity in setOf("pharmacy", "hospital", "clinic", "doctors") -> DAN_PHONG

                amenity in setOf("cafe", "restaurant", "bar", "pub", "fast_food") -> TU_TIEN_QUAN

                amenity == "marketplace" || shop == "mall" || shop == "supermarket" -> THUONG_HOI

                leisure in setOf("fitness_centre", "sports_centre", "pitch", "stadium", "track") ->
                    LUYEN_KHI_TRUONG

                amenity == "fountain" || natural == "spring" || natural == "water" -> LINH_TUYEN

                leisure in setOf("park", "garden", "nature_reserve") ||
                    landuse in setOf("forest", "grass", "meadow") -> PHUC_DIA

                else -> null
            }
        }
    }
}
