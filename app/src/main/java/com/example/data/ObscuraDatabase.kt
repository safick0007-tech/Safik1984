package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CookieEntity::class,
        HistoryEntity::class,
        ExtractedItemEntity::class,
        InterceptorRuleEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ObscuraDatabase : RoomDatabase() {
    abstract fun obscuraDao(): ObscuraDao

    companion object {
        @Volatile
        private var INSTANCE: ObscuraDatabase? = null

        fun getInstance(context: Context): ObscuraDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ObscuraDatabase::class.java,
                    "obscura_vault.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
