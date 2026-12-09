package com.example.howapp.utils

/**
 * Hệ thống Cảnh Giới Vô Hạn
 * Mỗi 10 cấp là 1 Đại Cảnh Giới.
 * Tên Cảnh Giới được ghép từ [Tiền tố Đại Cảnh Giới] + [Hậu tố Tiểu Cảnh Giới]
 */
object RealmSystem {

    private val majorRealms = listOf(
        "Luyện Khí", "Trúc Cơ", "Kim Đan", "Nguyên Anh", "Hóa Thần", 
        "Luyện Hư", "Hợp Thể", "Đại Thừa", "Độ Kiếp", "Chân Tiên",
        "Kim Tiên", "Thái Ất", "Đại La", "Đạo Tổ", "Thần Linh",
        "Vĩnh Hằng", "Hư Vô", "Sáng Thế", "Hỗn Độn", "Thái Sơ"
    )

    private val subSuffixes = listOf(
        "Sơ Kỳ", "Trung Kỳ", "Hậu Kỳ", "Viên Mãn", "Đỉnh Phong",
        "Nửa Bước Đột Phá", "Củng Cố Căn Cơ", "Chạm Đến Quy Luật", "Dung Hợp Thiên Địa", "Nghịch Thiên Cải Mệnh"
    )

    /**
     * Lấy tên đầy đủ của cảnh giới dựa trên level (vô hạn)
     */
    fun getFullRealmName(level: Int): String {
        val safeLevel = level.coerceAtLeast(0)
        val majorIndex = (safeLevel / 10)
        val minorIndex = (safeLevel % 10)

        val majorName = if (majorIndex < majorRealms.size) {
            majorRealms[majorIndex]
        } else {
            // Nếu vượt quá danh sách định sẵn, tự động sinh tên (Ví dụ: Thượng Cổ Tầng 1)
            "Thượng Cổ Tầng ${majorIndex - majorRealms.size + 1}"
        }

        val minorName = subSuffixes[minorIndex]

        return "$majorName • $minorName"
    }
    
    /**
     * Kiểm tra xem có phải mốc Đại Cảnh Giới không (10, 20, 30...)
     */
    fun isMajorBreakthrough(level: Int): Boolean {
        return level > 0 && level % 10 == 0
    }

    private const val MAX_PET_SLOTS = 6

    /**
     * Số linh thú được phép trang bị cùng lúc: mỗi Đại Cảnh Giới mở thêm một slot.
     * Đây là giới hạn cần thiết vì linh thú trang bị vừa cộng chỉ số vừa đánh kèm trong
     * chiến đấu, không có trần thì trang bị hết bộ sưu tập sẽ phá vỡ cân bằng.
     */
    fun petSlotsForLevel(level: Int): Int = (1 + level / 10).coerceIn(1, MAX_PET_SLOTS)
}
