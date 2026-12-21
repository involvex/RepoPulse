package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        WatchedItemEntity::class,
        WorkflowRunEntity::class,
        AlertEventEntity::class,
        SavedFilterEntity::class,
        DiscoverCacheEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class RepoPulseDatabase : RoomDatabase() {
    abstract fun watchedItemDao(): WatchedItemDao
    abstract fun workflowRunDao(): WorkflowRunDao
    abstract fun alertEventDao(): AlertEventDao
    abstract fun savedFilterDao(): SavedFilterDao
    abstract fun discoverCacheDao(): DiscoverCacheDao

    companion object {
        @Volatile
        private var INSTANCE: RepoPulseDatabase? = null

        fun getInstance(context: Context): RepoPulseDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RepoPulseDatabase::class.java,
                    "repopulse.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
