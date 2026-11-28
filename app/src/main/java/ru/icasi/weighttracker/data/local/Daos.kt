package ru.icasi.weighttracker.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profile WHERE id = 1 LIMIT 1")
    fun observeProfile(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE id = 1 LIMIT 1")
    suspend fun getProfileOnce(): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: UserProfileEntity)
}

@Dao
interface ScaleDeviceDao {
    @Query("SELECT * FROM scale_devices ORDER BY last_connected_at_epoch_ms DESC")
    fun observeDevices(): Flow<List<ScaleDeviceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(device: ScaleDeviceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(devices: List<ScaleDeviceEntity>)
}

@Dao
interface WeightRecordDao {
    @Query("SELECT * FROM weight_records ORDER BY timestamp_epoch_ms DESC")
    fun observeAllDesc(): Flow<List<WeightRecordEntity>>

    @Query("SELECT * FROM weight_records ORDER BY timestamp_epoch_ms DESC")
    suspend fun getAllDescOnce(): List<WeightRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: WeightRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<WeightRecordEntity>)

    @Query("UPDATE weight_records SET note = :note WHERE id = :recordId")
    suspend fun updateNote(recordId: Long, note: String)

    @Query("DELETE FROM weight_records WHERE id = :recordId")
    suspend fun deleteById(recordId: Long)

    @Query("DELETE FROM weight_records")
    suspend fun deleteAll()
}
