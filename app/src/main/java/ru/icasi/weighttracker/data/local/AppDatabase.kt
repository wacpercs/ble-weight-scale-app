package ru.icasi.weighttracker.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Локальная база данных Room приложения учёта взвешиваний.
 */
@Database(
    entities = [
        UserProfileEntity::class,
        ScaleDeviceEntity::class,
        WeightRecordEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userProfileDao(): UserProfileDao
    abstract fun scaleDeviceDao(): ScaleDeviceDao
    abstract fun weightRecordDao(): WeightRecordDao

    companion object {
        private const val DATABASE_NAME = "weight_scale_tracker.db"

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                ).build().also { instance = it }
            }
    }
}
