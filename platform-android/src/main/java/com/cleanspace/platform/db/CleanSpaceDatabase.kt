package com.cleanspace.platform.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

internal const val DATABASE_VERSION = 2

/** Every version needs a step here: there is deliberately no fallback that wipes decisions and the trash list. */
internal val DATABASE_MIGRATIONS: Array<Migration> = arrayOf(
    object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE media_item ADD COLUMN videoMidDHash INTEGER")
            db.execSQL("ALTER TABLE media_item ADD COLUMN videoEndDHash INTEGER")
        }
    }
)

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
    version = DATABASE_VERSION,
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
                ).addMigrations(*DATABASE_MIGRATIONS)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
