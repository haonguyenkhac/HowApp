package com.example.howapp.data.map

import com.example.howapp.data.QiType

data class MonsterDefinition(
    val id: String,
    val displayName: String,
    val emoji: String,
    val type: EncounterType,
    val rarity: Rarity,
    val element: QiType,
    val loreText: String? = null,
    // LINH_THU only: bonus applied to the character's stat when equipped in Linh Thú Các
    val statBonusType: StatType? = null,
    val statBonusAmount: Float = 0f,
    val baseCaptureDifficulty: Float = 0.3f,
    // YEU_THU only: scales monster HP/ATK and battle rewards
    val battleTier: Int = 1,
    // KY_NGO / BI_CANH only: instant reward on collection
    val rewardCurrency: CurrencyType? = null,
    val rewardAmount: Int = 0
)

object MonsterCatalog {

    val ALL: List<MonsterDefinition> = listOf(
        // --- Yêu Thú / Ma Vật (chỉ để giao đấu, không thu phục được) ---
        MonsterDefinition(
            "yt_xich_duyen_ho", "Xích Duyên Hồ", "🦊", EncounterType.YEU_THU, Rarity.UNCOMMON, QiType.FIRE,
            loreText = "Hồ ly lông đỏ như lửa, tính tình hung hãn, thường quấy nhiễu lữ khách qua đường.",
            battleTier = 2
        ),
        MonsterDefinition(
            "yt_thai_co_long_mang", "Thái Cổ Long Mãng", "🐉", EncounterType.YEU_THU, Rarity.LEGENDARY, QiType.CHAOS,
            loreText = "Mãng xà cổ đại mang huyết mạch Long tộc, uy áp bức người, cực kỳ nguy hiểm.",
            battleTier = 5
        ),
        MonsterDefinition(
            "yt_bang_suong_yeu_lang", "Băng Sương Yêu Lang", "🐺", EncounterType.YEU_THU, Rarity.RARE, QiType.WATER,
            loreText = "Sói yêu sinh ra nơi băng tuyết ngàn năm, hơi thở mang theo hàn khí thấu xương.",
            battleTier = 3
        ),
        MonsterDefinition(
            "yt_u_moc_tho_ma", "U Mộc Thọ Ma", "🌳", EncounterType.YEU_THU, Rarity.RARE, QiType.WOOD,
            loreText = "Cổ thụ ngàn năm nhiễm âm khí hóa yêu, rễ cây vươn dài như xúc tu.",
            battleTier = 3
        ),
        MonsterDefinition(
            "yt_thiet_giap_bo_cap", "Thiết Giáp Bọ Cạp", "🦂", EncounterType.YEU_THU, Rarity.UNCOMMON, QiType.METAL,
            loreText = "Bọ cạp mai cứng như thép, đuôi mang độc tố kịch độc.",
            battleTier = 2
        ),

        // --- Linh Thú (thu phục được, cộng thẳng chỉ số khi trang bị) ---
        MonsterDefinition(
            "lt_bich_lang_tho", "Bích Lăng Thỏ", "🐇", EncounterType.LINH_THU, Rarity.UNCOMMON, QiType.EARTH,
            loreText = "Thỏ ngọc lông biếc, tính tình hiền hòa, giúp chủ nhân củng cố căn cơ.",
            statBonusType = StatType.CON, statBonusAmount = 3.0f, baseCaptureDifficulty = 0.3f
        ),
        MonsterDefinition(
            "lt_tien_hac_co_phong", "Tiên Hạc Cổ Phong", "🕊️", EncounterType.LINH_THU, Rarity.RARE, QiType.WOOD,
            loreText = "Hạc tiên cưỡi gió, thân pháp phiêu dật, ban tặng sự nhanh nhẹn tuyệt vời.",
            statBonusType = StatType.DEX, statBonusAmount = 3.0f, baseCaptureDifficulty = 0.5f
        ),
        MonsterDefinition(
            "lt_hoa_loi_bao", "Hỏa Lôi Báo", "🐆", EncounterType.LINH_THU, Rarity.RARE, QiType.FIRE,
            loreText = "Báo lửa tốc độ như chớp, sức mạnh cuồng bạo tiềm tàng trong từng bước chân.",
            statBonusType = StatType.STR, statBonusAmount = 3.0f, baseCaptureDifficulty = 0.5f
        ),
        MonsterDefinition(
            "lt_thai_co_bich_qui", "Thái Cổ Bích Quy", "🐢", EncounterType.LINH_THU, Rarity.EPIC, QiType.EARTH,
            loreText = "Rùa biếc cổ đại, mai cứng tựa thành trì, che chở chủ nhân khỏi vạn kiếp nạn.",
            statBonusType = StatType.RES, statBonusAmount = 3.0f, baseCaptureDifficulty = 0.65f
        ),
        MonsterDefinition(
            "lt_tuong_tu_dieu", "Tương Tụ Điểu", "🦜", EncounterType.LINH_THU, Rarity.EPIC, QiType.CHAOS,
            loreText = "Linh điểu ngũ sắc hội tụ khí vận trời đất, mang lại may mắn hiếm có.",
            statBonusType = StatType.LUK, statBonusAmount = 3.0f, baseCaptureDifficulty = 0.65f
        ),

        // --- Kỳ Ngộ & Linh Dược (nhặt thưởng tức thì, không chiến đấu/không thu phục) ---
        MonsterDefinition(
            "kn_linh_duoc_dien", "Linh Dược Điền", "🌿", EncounterType.KY_NGO, Rarity.COMMON, QiType.WOOD,
            loreText = "Một khoảnh ruộng linh dược mọc hoang, hương thơm thanh khiết tỏa khắp không gian.",
            rewardCurrency = CurrencyType.LINH_THACH, rewardAmount = 15
        ),
        MonsterDefinition(
            "bc_co_tien_dong_phu", "Cổ Tiên Động Phủ", "⛩️", EncounterType.BI_CANH, Rarity.RARE, QiType.CHAOS,
            loreText = "Một động phủ cổ xưa ẩn mình sau vách đá, dường như còn sót lại di vật của tiền nhân.",
            rewardCurrency = CurrencyType.BUA_THU_PHUC, rewardAmount = 2
        ),
        MonsterDefinition(
            "bc_thien_thach_linh_mo", "Thiên Thạch Linh Mỏ", "☄️", EncounterType.BI_CANH, Rarity.EPIC, QiType.METAL,
            loreText = "Miệng mỏ lộ ra từ thiên thạch rơi xuống ngàn năm trước, khoáng linh khí đậm đặc.",
            rewardCurrency = CurrencyType.LINH_THACH, rewardAmount = 40
        )
    )

    fun byId(id: String): MonsterDefinition? = ALL.firstOrNull { it.id == id }

    fun weightedPoolFor(type: EncounterType): List<MonsterDefinition> = ALL.filter { it.type == type }
}
