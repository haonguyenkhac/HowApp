package com.example.howapp.data.map

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "linh_thu")
data class LinhThuEntity(
    @PrimaryKey(autoGenerate = true) val uid: Long = 0,
    val monsterDefId: String,
    val caughtAtEpochMillis: Long,
    val caughtAtLat: Double,
    val caughtAtLng: Double,
    val nickname: String? = null,
    val equipped: Boolean = false
)
