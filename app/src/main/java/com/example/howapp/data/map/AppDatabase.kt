package com.example.howapp.data.map

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        LinhThuEntity::class,
        SpawnEntity::class,
        PlayerCurrencyEntity::class,
        DailyQuestEntity::class,
        LinhDiaPoiEntity::class,
        MapTileEntity::class,
        EquipmentEntity::class,
        PillStockEntity::class,
        PillEffectEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun mapDao(): MapDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "howapp_map.db"
                )
                    // No migration framework yet; feature is still in dev, acceptable to
                    // wipe local map data (spawns/pets) on schema changes for now.
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build().also { INSTANCE = it }
            }
    }
}
