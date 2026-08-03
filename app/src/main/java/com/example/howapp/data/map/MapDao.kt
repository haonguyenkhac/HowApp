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

    // --- Nhật Khoá (nhiệm vụ hằng ngày) ---

    @Query("SELECT * FROM daily_quest WHERE id = 0")
    fun observeDailyQuest(): Flow<DailyQuestEntity?>

    @Query("SELECT * FROM daily_quest WHERE id = 0")
    suspend fun getDailyQuest(): DailyQuestEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDailyQuestIfAbsent(progress: DailyQuestEntity)

    @Query(
        "UPDATE daily_quest SET dateKey = :dateKey, steps = 0, monstersSlain = 0, " +
            "petsCaptured = 0, resourcesGathered = 0, cultivationSessions = 0, claimedMask = 0 WHERE id = 0"
    )
    suspend fun resetDailyQuest(dateKey: String)

    /** Bước chân là giá trị tuyệt đối của ngày (Health Connect trả tổng), nên gán thẳng chứ không cộng dồn. */
    @Query("UPDATE daily_quest SET steps = :steps WHERE id = 0")
    suspend fun setDailyQuestSteps(steps: Int)

    @Query("UPDATE daily_quest SET monstersSlain = monstersSlain + 1 WHERE id = 0")
    suspend fun incrementMonstersSlain()

    @Query("UPDATE daily_quest SET petsCaptured = petsCaptured + 1 WHERE id = 0")
    suspend fun incrementPetsCaptured()

    @Query("UPDATE daily_quest SET resourcesGathered = resourcesGathered + 1 WHERE id = 0")
    suspend fun incrementResourcesGathered()

    @Query("UPDATE daily_quest SET cultivationSessions = cultivationSessions + 1 WHERE id = 0")
    suspend fun incrementCultivationSessions()

    @Query("UPDATE daily_quest SET claimedMask = claimedMask | :bit WHERE id = 0")
    suspend fun markDailyQuestClaimed(bit: Int)

    // --- Linh địa (POI thật ngoài đời) ---

    @Query("SELECT * FROM linh_dia_poi")
    fun observeAllPois(): Flow<List<LinhDiaPoiEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPois(pois: List<LinhDiaPoiEntity>)

    @Query("SELECT * FROM map_tile_state WHERE tileKey = :tileKey")
    suspend fun getTileState(tileKey: String): MapTileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTileState(tile: MapTileEntity)

    @Query("SELECT tileKey FROM map_tile_state")
    suspend fun loadedTileKeys(): List<String>

    // --- Trang bị ---

    @Query("SELECT * FROM player_equipment ORDER BY acquiredAtEpochMillis DESC")
    fun observeEquipment(): Flow<List<EquipmentEntity>>

    @Insert
    suspend fun insertEquipment(item: EquipmentEntity): Long

    @Query("SELECT * FROM player_equipment WHERE uid = :uid")
    suspend fun getEquipment(uid: Long): EquipmentEntity?

    /** Bỏ trang bị mọi món cùng vị trí — mỗi vị trí chỉ mang được một món. */
    @Query("UPDATE player_equipment SET equipped = 0 WHERE slot = :slot")
    suspend fun clearSlot(slot: String)

    @Query("UPDATE player_equipment SET equipped = :equipped WHERE uid = :uid")
    suspend fun setEquipmentEquipped(uid: Long, equipped: Boolean)

    @Query("UPDATE player_equipment SET upgradeLevel = upgradeLevel + 1 WHERE uid = :uid")
    suspend fun incrementUpgradeLevel(uid: Long)

    // --- Đan dược ---

    @Query("SELECT * FROM player_pills")
    fun observePills(): Flow<List<PillStockEntity>>

    @Query("SELECT * FROM player_pills WHERE defId = :defId")
    suspend fun getPillStock(defId: String): PillStockEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPillStock(stock: PillStockEntity)

    @Query("SELECT * FROM pill_effects WHERE id = 0")
    fun observePillEffects(): Flow<PillEffectEntity?>

    @Query("SELECT * FROM pill_effects WHERE id = 0")
    suspend fun getPillEffects(): PillEffectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPillEffects(effects: PillEffectEntity)
}
