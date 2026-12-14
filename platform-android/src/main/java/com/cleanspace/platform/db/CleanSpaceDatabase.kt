package com.cleanspace.platform.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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
    version = 2,
    exportSchema = true
)
abstract class CleanSpaceDatabase : RoomDatabase() {
    abstract fun mediaItemDao(): MediaItemDao
    abstract fun decisionDao(): DecisionDao
    abstract fun batchDao(): BatchDao
    abstract fun trashEntryDao(): TrashEntryDao
    abstract fun progressDao(): ProgressDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE media_item ADD COLUMN videoMidDHash INTEGER")
                db.execSQL("ALTER TABLE media_item ADD COLUMN videoEndDHash INTEGER")
            }
        }

        @Volatile
        private var INSTANCE: CleanSpaceDatabase? = null

        fun getInstance(context: Context): CleanSpaceDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CleanSpaceDatabase::class.java,
                    "cleanspace.db"
                ).addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
