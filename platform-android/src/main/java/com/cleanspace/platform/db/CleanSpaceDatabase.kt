package com.cleanspace.platform.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        MediaItemEntity::class,
        ItemGroupEntity::class,
        GroupMemberEntity::class,
        DecisionEntity::class,
        BatchEntity::class,
        TrashEntryEntity::class,
        ProgressEntity::class,
        MonthStatusEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class CleanSpaceDatabase : RoomDatabase() {
    abstract fun mediaItemDao(): MediaItemDao
    abstract fun decisionDao(): DecisionDao
    abstract fun batchDao(): BatchDao
    abstract fun trashEntryDao(): TrashEntryDao
    abstract fun progressDao(): ProgressDao

    companion object {
        @Volatile
        private var INSTANCE: CleanSpaceDatabase? = null

        fun getInstance(context: Context): CleanSpaceDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CleanSpaceDatabase::class.java,
                    "cleanspace.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
        }
    }
}
