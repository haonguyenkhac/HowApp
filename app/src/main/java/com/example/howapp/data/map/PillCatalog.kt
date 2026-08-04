package com.example.howapp.data.map

/**
 * Đan dược: chỗ tiêu Yêu Đan.
 *
 * Cả ba loại đều là **hiệu ứng dùng một lần cho lần hành động tới**, cố ý không làm buff theo
 * thời gian. Lý do: buff hết hạn theo giờ buộc người chơi phải mở app đúng lúc, còn hiệu ứng
 * "dành cho lần sau" thì dùng khi nào cũng được — phù hợp với một game mà người chơi mở app
 * vài lần mỗi ngày chứ không ngồi liên tục.
 */
enum class PillDef(
    val displayName: String,
    val emoji: String,
    val loreText: String,
    val effectText: String,
    val costYeuDan: Int,
    val costLinhThach: Int,
    /** Cảnh giới tối thiểu mới luyện được. */
    val requiredLevel: Int = 1
) {
    TU_KHI_DAN(
        "Tụ Khí Đan", "🟢",
        "Đan dược cơ bản, ép linh khí tán mát trong người tụ lại một chỗ.",
        "Lần luyện công tới nhận thêm 50% tu vi",
        costYeuDan = 1, costLinhThach = 40
    ),
    NGUNG_THAN_DAN(
        "Ngưng Thần Đan", "🔵",
        "Uống vào thì thần thức tĩnh lặng, vòng phong ấn vẽ ra cũng vững hơn.",
        "Lần thu phục tới tăng 20% tỉ lệ thành công",
        costYeuDan = 2, costLinhThach = 60
    ),
    PHA_CANH_DAN(
        "Phá Cảnh Đan", "🟣",
        "Đan dược trấn giữ đạo tâm, giúp vượt thiên kiếp mà không bị phản phệ.",
        "Bảo đảm vượt thiên kiếp một lần",
        costYeuDan = 5, costLinhThach = 200, requiredLevel = 10
    );

    companion object {
        fun byName(name: String): PillDef? = entries.firstOrNull { it.name == name }
    }
}
