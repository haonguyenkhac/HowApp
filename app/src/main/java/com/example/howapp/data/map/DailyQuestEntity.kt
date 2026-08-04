package com.example.howapp.data.map

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Tiến độ Nhật Khoá (nhiệm vụ hằng ngày). Chỉ tồn tại duy nhất một hàng (id = 0):
 * khi sang ngày mới, các counter được reset tại chỗ thay vì thêm hàng mới, nên bảng
 * không phình theo thời gian và cũng không cần dọn dẹp định kỳ.
 */
@Entity(tableName = "daily_quest")
data class DailyQuestEntity(
    @PrimaryKey val id: Int = 0,
    /** Ngày địa phương dạng yyyy-MM-dd; khác ngày hiện tại là dấu hiệu cần reset. */
    val dateKey: String = "",
    val steps: Int = 0,
    val monstersSlain: Int = 0,
    val petsCaptured: Int = 0,
    val resourcesGathered: Int = 0,
    val cultivationSessions: Int = 0,
    /** Bitmask theo DailyQuest.ordinal — nhiệm vụ đã nhận thưởng thì không nhận lại. */
    val claimedMask: Int = 0
)

/**
 * Năm Nhật Khoá bám đúng vòng lặp lõi đang có: đi bộ (Health Connect), luyện công
 * (đồng bộ), trảm yêu, thu phục và thải linh (bản đồ). Không thêm nguồn dữ liệu mới.
 */
enum class DailyQuest(
    val title: String,
    val description: String,
    val target: Int,
    val rewardCurrency: CurrencyType?,
    val rewardAmount: Int,
    val rewardExp: Float
) {
    HANH_CUOC(
        "Hành Cước Tam Thiên",
        "Đi bộ 3.000 bước ngoài đời để dẫn động linh khí toàn thân",
        target = 3000, rewardCurrency = CurrencyType.LINH_THACH, rewardAmount = 30, rewardExp = 40f
    ),
    LUYEN_CONG(
        "Luyện Công Nhật Khoá",
        "Hoàn tất một lần luyện hoá linh khí đã hấp thu",
        target = 1, rewardCurrency = CurrencyType.LINH_THACH, rewardAmount = 15, rewardExp = 25f
    ),
    TRAM_YEU(
        "Trảm Yêu Trừ Ma",
        "Hạ 3 yêu thú trên bản đồ",
        target = 3, rewardCurrency = CurrencyType.YEU_DAN, rewardAmount = 1, rewardExp = 60f
    ),
    THU_PHUC(
        "Thu Phục Linh Thú",
        "Thu phục 1 linh thú về Linh Thú Các",
        target = 1, rewardCurrency = CurrencyType.BUA_THU_PHUC, rewardAmount = 1, rewardExp = 50f
    ),
    THAI_LINH(
        "Thải Linh Tầm Bảo",
        "Thu thập 3 kỳ ngộ hoặc bí cảnh",
        target = 3, rewardCurrency = CurrencyType.LINH_THACH, rewardAmount = 25, rewardExp = 30f
    );

    val bit: Int get() = 1 shl ordinal

    fun progressOf(progress: DailyQuestEntity): Int = when (this) {
        HANH_CUOC -> progress.steps
        LUYEN_CONG -> progress.cultivationSessions
        TRAM_YEU -> progress.monstersSlain
        THU_PHUC -> progress.petsCaptured
        THAI_LINH -> progress.resourcesGathered
    }

    fun isComplete(progress: DailyQuestEntity): Boolean = progressOf(progress) >= target
    fun isClaimed(progress: DailyQuestEntity): Boolean = (progress.claimedMask and bit) != 0
    fun canClaim(progress: DailyQuestEntity): Boolean = isComplete(progress) && !isClaimed(progress)

    companion object {
        fun claimableCount(progress: DailyQuestEntity?): Int =
            if (progress == null) 0 else entries.count { it.canClaim(progress) }
    }
}
