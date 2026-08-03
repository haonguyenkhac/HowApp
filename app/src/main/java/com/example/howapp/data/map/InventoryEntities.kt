package com.example.howapp.data.map

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Một món trang bị Đạo Hữu đang sở hữu. Mua nhiều lần thì có nhiều bản, cường hoá riêng. */
@Entity(tableName = "player_equipment")
data class EquipmentEntity(
    @PrimaryKey(autoGenerate = true) val uid: Long = 0,
    val defId: String,
    /**
     * Lưu lặp vị trí ở đây dù catalog đã có, để truy vấn "bỏ trang bị mọi món cùng vị trí"
     * làm được trong một câu SQL. Không có cột này thì Room không biết slot của món nào cả.
     */
    val slot: String,
    val upgradeLevel: Int = 0,
    val equipped: Boolean = false,
    val acquiredAtEpochMillis: Long = 0
) {
    val def: EquipmentDef?
        get() = EquipmentCatalog.byId(defId)
}

/** Số lượng từng loại đan dược trong kho. */
@Entity(tableName = "player_pills")
data class PillStockEntity(
    @PrimaryKey val defId: String,
    val count: Int = 0
)

/**
 * Các hiệu ứng đan dược đang chờ phát tác. Một hàng duy nhất (id = 0).
 *
 * Tách khỏi bảng số lượng vì đây là **trạng thái**, không phải tài sản: uống đan là chuyển một
 * viên từ kho sang một lá cờ ở đây, rồi lá cờ bị tiêu khi hành động tương ứng xảy ra.
 */
@Entity(tableName = "pill_effects")
data class PillEffectEntity(
    @PrimaryKey val id: Int = 0,
    val expBoostActive: Boolean = false,
    val captureBoostActive: Boolean = false,
    val tribulationShieldActive: Boolean = false
)
