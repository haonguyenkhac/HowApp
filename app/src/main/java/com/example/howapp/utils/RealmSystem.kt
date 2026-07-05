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
        val majorIndex = (level / 10)
        val minorIndex = (level % 10)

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
}
