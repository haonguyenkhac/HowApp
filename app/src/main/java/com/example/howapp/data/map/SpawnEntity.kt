package com.example.howapp.data.map

import androidx.room.Entity

enum class SpawnStatus { ACTIVE, CAPTURED, EXPIRED }

@Entity(tableName = "spawn_state", primaryKeys = ["spawnId"])
data class SpawnEntity(
    val spawnId: String,
    val monsterDefId: String,
    val lat: Double,
    val lng: Double,
    val expiresAtEpochMillis: Long,
    val status: String
)
