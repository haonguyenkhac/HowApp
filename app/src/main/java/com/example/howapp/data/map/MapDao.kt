package com.example.howapp.data.map

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MapDao {

    @Query("SELECT * FROM linh_thu ORDER BY caughtAtEpochMillis DESC")
    fun observeCaughtPets(): Flow<List<LinhThuEntity>>

    @Insert
    suspend fun insertCaughtPet(pet: LinhThuEntity): Long

    @Query("SELECT * FROM spawn_state WHERE status = 'ACTIVE'")
    fun observeActiveSpawns(): Flow<List<SpawnEntity>>

    @Query("SELECT * FROM spawn_state WHERE spawnId = :spawnId LIMIT 1")
    suspend fun getSpawn(spawnId: String): SpawnEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSpawnIfAbsent(spawn: SpawnEntity)

    @Query("UPDATE spawn_state SET status = :status WHERE spawnId = :spawnId")
    suspend fun updateSpawnStatus(spawnId: String, status: String)

    @Query("DELETE FROM spawn_state WHERE expiresAtEpochMillis < :nowMillis AND status != 'CAPTURED'")
    suspend fun purgeExpiredSpawns(nowMillis: Long)

    @Query("UPDATE linh_thu SET equipped = :equipped WHERE uid = :uid")
    suspend fun setPetEquipped(uid: Long, equipped: Boolean)

    @Query("SELECT * FROM player_currency WHERE id = 0")
    fun observeCurrency(): Flow<PlayerCurrencyEntity?>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun seedCurrencyIfAbsent(currency: PlayerCurrencyEntity = PlayerCurrencyEntity(buaThuPhuc = 3))

    @Query("UPDATE player_currency SET linhThach = linhThach + :amount WHERE id = 0")
    suspend fun addLinhThach(amount: Int)

    @Query("UPDATE player_currency SET yeuDan = yeuDan + :amount WHERE id = 0")
    suspend fun addYeuDan(amount: Int)

    @Query("UPDATE player_currency SET buaThuPhuc = buaThuPhuc + :amount WHERE id = 0")
    suspend fun addBuaThuPhuc(amount: Int)
}
