package com.example.howapp.data.map

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "player_currency")
data class PlayerCurrencyEntity(
    @PrimaryKey val id: Int = 0,
    val linhThach: Int = 0,
    val yeuDan: Int = 0,
    val buaThuPhuc: Int = 0
)
