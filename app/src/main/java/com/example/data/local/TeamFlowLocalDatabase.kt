package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [CachedTaskEntity::class], version = 2, exportSchema = false)
abstract class TeamFlowLocalDatabase : RoomDatabase() {
    abstract fun cachedTaskDao(): CachedTaskDao

    companion object {
        @Volatile
        private var INSTANCE: TeamFlowLocalDatabase? = null

        fun getInstance(context: Context): TeamFlowLocalDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    TeamFlowLocalDatabase::class.java,
                    "teamflow_local_db"
                ).fallbackToDestructiveMigration(dropAllTables = true).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
