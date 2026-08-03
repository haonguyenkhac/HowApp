package com.example.howapp.ar

import com.example.howapp.data.map.MonsterDefinition

/** Việc Đạo Hữu định làm trong Cảnh Giới AR. */
enum class ArKind {
    /** Thu phục linh thú: phải phong ấn nó bằng Phong Ấn Phù. */
    THU_PHUC,
    /** Khai mở bí cảnh/kỳ ngộ: vẽ Khai Môn Phù để phá vỡ pháp trận. */
    KHAI_BI_CANH,
    /** Triệu hồi linh thú đã thu phục ra ngắm, không có thử thách. */
    TRIEU_HOI
}

/**
 * Một phiên AR.
 *
 * Hướng neo **không** nằm ở đây: thực thể được đặt ngay trước mặt Đạo Hữu lúc mở camera
 * (xem `rememberArAnchor`). Bản trước neo theo hướng la bàn suy từ `spawnId`, nghĩa là mục
 * tiêu có thể ở sau lưng và phải quay nửa vòng mới thấy — quá khó và không giống Pokémon GO.
 */
data class ArSession(
    val kind: ArKind,
    val monster: MonsterDefinition,
    /** Chỉ dùng cho THU_PHUC: tỉ lệ thành công cơ bản trước khi tính điểm phù chú. */
    val baseSuccessChance: Float = 0.5f
) {
    /** Hơi dưới đường chân trời để thực thể như đang đứng trên mặt đất, không lơ lửng giữa trời. */
    val anchorPitchDeg: Float = -6f

    val requiredTalisman: TalismanRecognizer.Talisman? = when (kind) {
        ArKind.THU_PHUC -> TalismanRecognizer.Talisman.PHONG_AN
        ArKind.KHAI_BI_CANH -> TalismanRecognizer.Talisman.KHAI_MON
        ArKind.TRIEU_HOI -> null
    }

    val title: String = when (kind) {
        ArKind.THU_PHUC -> "Thu Phục Linh Thú"
        ArKind.KHAI_BI_CANH -> "Khai Mở Bí Cảnh"
        ArKind.TRIEU_HOI -> "Triệu Hồi Linh Thú"
    }
}

/**
 * Phù chú nào ra chiêu nào trong AR chiến đấu. Cố ý dùng lại đúng bốn kỹ năng của combat
 * thường (xem BattleSkill) để mọi cân bằng sát thương vẫn nằm một chỗ ở BattleCalculator —
 * AR chỉ đổi *cách nhập lệnh*, không đổi hệ số.
 */
fun TalismanRecognizer.Talisman.toBattleSkill(): com.example.howapp.viewmodel.BattleSkill =
    when (this) {
        TalismanRecognizer.Talisman.TRAN_YEU ->
            com.example.howapp.viewmodel.BattleSkill.TRAM_TIEN_KIEM
        TalismanRecognizer.Talisman.LOI_DINH ->
            com.example.howapp.viewmodel.BattleSkill.CUU_THIEN_LOI_DINH
        TalismanRecognizer.Talisman.PHONG_AN ->
            com.example.howapp.viewmodel.BattleSkill.HO_THE_TU_KHI
        TalismanRecognizer.Talisman.KHAI_MON ->
            com.example.howapp.viewmodel.BattleSkill.TRAM_SAT_THAN_THONG
    }

/** Kết quả sau khi vẽ phù chú. */
data class ArOutcome(
    val success: Boolean,
    val talisman: TalismanRecognizer.Talisman?,
    /** Độ chuẩn của nét vẽ 0..1, dùng để cộng thêm tỉ lệ thành công. */
    val accuracy: Float,
    val message: String
)
