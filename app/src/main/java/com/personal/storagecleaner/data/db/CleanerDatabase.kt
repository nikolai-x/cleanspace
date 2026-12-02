package com.personal.storagecleaner.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class CleanerTypeConverters {
    @TypeConverter
    fun fromReviewedState(value: ReviewedState): String = value.name

    @TypeConverter
    fun toReviewedState(value: String): ReviewedState = ReviewedState.valueOf(value)

    @TypeConverter
    fun fromFileCategory(value: FileCategory): String = value.name

    @TypeConverter
    fun toFileCategory(value: String): FileCategory = FileCategory.valueOf(value)
}

@Database(
    entities = [
        FileRecordEntity::class,
        TrashedHoldingEntity::class,
        CrossAlbumExemptionEntity::class,
        ProtectedPathEntity::class,
        PreferenceStatEntity::class
    ],
    version = 3,
    exportSchema = true
)
@TypeConverters(CleanerTypeConverters::class)
abstract class CleanerDatabase : RoomDatabase() {
    abstract fun fileRecordDao(): FileRecordDao
    abstract fun trashedHoldingDao(): TrashedHoldingDao
    abstract fun crossAlbumExemptionDao(): CrossAlbumExemptionDao
    abstract fun protectedPathDao(): ProtectedPathDao
    abstract fun preferenceStatDao(): PreferenceStatDao

    companion object {
        @Volatile
        private var INSTANCE: CleanerDatabase? = null

        fun getInstance(context: Context): CleanerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CleanerDatabase::class.java,
                    "s23_storage_cleaner.db"
                ).fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
