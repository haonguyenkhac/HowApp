package com.example.howapp.data.map

/** Bốn vị trí trang bị. Mỗi vị trí chỉ mang được một món cùng lúc. */
enum class EquipmentSlot(val displayName: String, val emoji: String) {
    VU_KHI("Vũ Khí", "🗡️"),
    HO_GIAP("Hộ Giáp", "🛡️"),
    PHAP_BAO("Pháp Bảo", "🔮"),
    LINH_GIOI("Linh Giới", "💍")
}

/**
 * Một món trang bị. [statBonuses] là chỉ số cộng ở cấp cường hoá 0; mỗi cấp cường hoá cộng
 * thêm [UPGRADE_STEP_RATIO] của giá trị gốc.
 *
 * Đây là chỗ tiêu Linh Thạch đầu tiên của game. Trước đó Linh Thạch và Yêu Đan chỉ có nguồn
 * thu, không có chỗ tiêu — nên số cứ phình lên và mọi phần thưởng mất dần ý nghĩa.
 */
data class EquipmentDef(
    val id: String,
    val displayName: String,
    val slot: EquipmentSlot,
    val rarity: Rarity,
    val loreText: String,
    val statBonuses: Map<StatType, Float>,
    /** Giá mua bằng Linh Thạch. */
    val priceLinhThach: Int,
    /** Cảnh giới tối thiểu mới mua được, chặn việc dồn tiền mua đồ cuối game từ sớm. */
    val requiredLevel: Int = 1
) {
    /** Chỉ số thực tế ở một cấp cường hoá. */
    fun bonusesAt(upgradeLevel: Int): Map<StatType, Float> {
        val multiplier = 1f + upgradeLevel * UPGRADE_STEP_RATIO
        return statBonuses.mapValues { (_, base) -> base * multiplier }
    }

    /**
     * Giá cường hoá lên cấp tiếp theo. Tăng theo bậc hai để cấp cao trở thành mục tiêu dài hạn
     * chứ không phải thứ mua hết trong một buổi.
     */
    fun upgradeCost(currentLevel: Int): Int =
        (priceLinhThach * 0.6f * (currentLevel + 1) * (currentLevel + 1)).toInt()

    companion object {
        const val MAX_UPGRADE_LEVEL = 5
        const val UPGRADE_STEP_RATIO = 0.22f
    }
}

object EquipmentCatalog {

    val ALL: List<EquipmentDef> = listOf(
        // --- Vũ Khí: thiên về sát thương ---
        EquipmentDef(
            "wp_thanh_phong_kiem", "Thanh Phong Kiếm", EquipmentSlot.VU_KHI, Rarity.COMMON,
            "Kiếm sắt thường được tán tu rèn lấy, nhẹ và bén, đủ dùng khi mới nhập đạo.",
            mapOf(StatType.STR to 3f), priceLinhThach = 60
        ),
        EquipmentDef(
            "wp_liet_diem_dao", "Liệt Diễm Đao", EquipmentSlot.VU_KHI, Rarity.RARE,
            "Đao thân hằn vân lửa, mỗi nhát chém kéo theo hỏa khí thiêu đốt.",
            mapOf(StatType.STR to 7f, StatType.PER to 2f), priceLinhThach = 260, requiredLevel = 10
        ),
        EquipmentDef(
            "wp_tram_tien_thanh_phong", "Trảm Tiên Thần Phong", EquipmentSlot.VU_KHI, Rarity.EPIC,
            "Truyền rằng từng chém đứt khí vận của một vị tiên nhân.",
            mapOf(StatType.STR to 14f, StatType.PER to 5f), priceLinhThach = 900, requiredLevel = 30
        ),

        // --- Hộ Giáp: thiên về chống chịu ---
        EquipmentDef(
            "ar_thanh_bo_y", "Thanh Bố Y", EquipmentSlot.HO_GIAP, Rarity.COMMON,
            "Áo vải thô nhuộm khí linh, che được phong sương chứ chưa che được đao kiếm.",
            mapOf(StatType.CON to 3f), priceLinhThach = 55
        ),
        EquipmentDef(
            "ar_huyen_quy_giap", "Huyền Quy Giáp", EquipmentSlot.HO_GIAP, Rarity.RARE,
            "Giáp ghép từ mai huyền quy ngàn năm, nặng nhưng vững như thành trì.",
            mapOf(StatType.CON to 6f, StatType.RES to 4f), priceLinhThach = 250, requiredLevel = 10
        ),
        EquipmentDef(
            "ar_bat_hoai_kim_than", "Bất Hoại Kim Thân Giáp", EquipmentSlot.HO_GIAP, Rarity.EPIC,
            "Giáp tôi bằng kim tinh trong lò địa hỏa, đao thương khó để lại vết.",
            mapOf(StatType.CON to 12f, StatType.RES to 9f), priceLinhThach = 880, requiredLevel = 30
        ),

        // --- Pháp Bảo: thiên về pháp lực ---
        EquipmentDef(
            "tb_tu_khi_ngoc", "Tụ Khí Ngọc", EquipmentSlot.PHAP_BAO, Rarity.COMMON,
            "Viên ngọc nhỏ giúp tụ linh khí quanh thân, người mới tu ai cũng có một cái.",
            mapOf(StatType.INT to 3f), priceLinhThach = 65
        ),
        EquipmentDef(
            "tb_cuu_diep_linh_lien", "Cửu Diệp Linh Liên", EquipmentSlot.PHAP_BAO, Rarity.RARE,
            "Sen chín cánh nở trong linh tuyền, thần thức người mang trở nên minh triết.",
            mapOf(StatType.INT to 6f, StatType.WIS to 4f), priceLinhThach = 270, requiredLevel = 10
        ),
        EquipmentDef(
            "tb_hon_don_chung", "Hỗn Độn Chung", EquipmentSlot.PHAP_BAO, Rarity.EPIC,
            "Chuông cổ vang lên thì quy luật ngũ hành quanh đó tạm thời bị nhiễu loạn.",
            mapOf(StatType.INT to 12f, StatType.WIL to 7f), priceLinhThach = 920, requiredLevel = 30
        ),

        // --- Linh Giới: thiên về vận khí và thân pháp ---
        EquipmentDef(
            "rg_tang_vat_gioi", "Tàng Vật Giới", EquipmentSlot.LINH_GIOI, Rarity.COMMON,
            "Nhẫn trữ vật cỡ nhỏ, đeo lâu thì tay chân nhẹ nhõm hơn.",
            mapOf(StatType.DEX to 3f), priceLinhThach = 70
        ),
        EquipmentDef(
            "rg_phuc_van_gioi", "Phúc Vân Giới", EquipmentSlot.LINH_GIOI, Rarity.RARE,
            "Nhẫn khắc vân mây lành, người đeo thường gặp chuyện may hơn lẽ thường.",
            mapOf(StatType.LUK to 6f, StatType.DEX to 2f), priceLinhThach = 280, requiredLevel = 10
        ),
        EquipmentDef(
            "rg_thien_menh_gioi", "Thiên Mệnh Giới", EquipmentSlot.LINH_GIOI, Rarity.EPIC,
            "Truyền rằng ai đeo được nó thì thiên mệnh cũng phải nhường một bước.",
            mapOf(StatType.LUK to 11f, StatType.CHA to 6f), priceLinhThach = 950, requiredLevel = 30
        )
    )

    fun byId(id: String): EquipmentDef? = ALL.firstOrNull { it.id == id }

    fun forSlot(slot: EquipmentSlot): List<EquipmentDef> = ALL.filter { it.slot == slot }
}
