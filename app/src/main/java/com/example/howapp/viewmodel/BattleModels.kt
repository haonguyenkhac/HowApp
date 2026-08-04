package com.example.howapp.viewmodel

import com.example.howapp.data.map.MonsterDefinition

data class PlayerBattleStats(
    val level: Int,
    val str: Float,
    val dex: Float,
    val con: Float,
    val int: Float,
    val wis: Float,
    val wil: Float,
    val cha: Float,
    val luk: Float,
    val per: Float,
    val res: Float
)

enum class BattleSkill(val displayName: String, val mpCost: Float) {
    TRAM_TIEN_KIEM("Trảm Tiên Kiếm", 0f),
    CUU_THIEN_LOI_DINH("Cửu Thiên Lôi Đình", 25f),
    HO_THE_TU_KHI("Hộ Thể Tụ Khí", 15f),
    TRAM_SAT_THAN_THONG("Trảm Sát Thần Thông", 40f)
}

enum class BattleOutcome { VICTORY, DEFEAT, FLED }

data class BattleUiState(
    val spawnId: String,
    val monster: MonsterDefinition,
    /** Linh thú đang trang bị, đánh kèm mỗi lượt. */
    val pets: List<MonsterDefinition> = emptyList(),
    /** Ngũ hành bản thân lúc vào trận, dùng để hiển thị quan hệ tương sinh tương khắc. */
    val playerElement: com.example.howapp.data.QiType = com.example.howapp.data.QiType.EARTH,
    /** Trận này đang diễn ra trong Cảnh Giới AR thay vì hộp thoại thường. */
    val arMode: Boolean = false,
    val playerHp: Float,
    val playerMaxHp: Float,
    val playerMp: Float,
    val playerMaxMp: Float,
    val monsterHp: Float,
    val monsterMaxHp: Float,
    val log: List<String> = emptyList(),
    val defenseBuffActive: Boolean = false,
    val outcome: BattleOutcome? = null,
    val rewardExp: Float = 0f,
    val rewardLinhThach: Int = 0,
    val rewardYeuDan: Boolean = false
)
