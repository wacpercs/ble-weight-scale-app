package ru.icasi.weighttracker.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Таблица профиля пользователя в локальной БД SQLite.
 */
@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey
    val id: Int = 1,
    val name: String,
    @ColumnInfo(name = "height_cm")
    val heightCm: Float,
    @ColumnInfo(name = "target_weight_kg")
    val targetWeightKg: Float,
    val unit: String,
    @ColumnInfo(name = "updated_at_epoch_ms")
    val updatedAtEpochMs: Long
)

/**
 * Таблица сопряжённых и обнаруженных напольных весов.
 */
@Entity(tableName = "scale_devices")
data class ScaleDeviceEntity(
    @PrimaryKey
    @ColumnInfo(name = "mac_address")
    val macAddress: String,
    val name: String,
    @ColumnInfo(name = "protocol_type")
    val protocolType: String,
    @ColumnInfo(name = "last_rssi")
    val lastRssi: Int,
    @ColumnInfo(name = "last_connected_at_epoch_ms")
    val lastConnectedAtEpochMs: Long
)

/**
 * Таблица журнала измерений массы тела.
 */
@Entity(
    tableName = "weight_records",
    foreignKeys = [
        ForeignKey(
            entity = ScaleDeviceEntity::class,
            parentColumns = ["mac_address"],
            childColumns = ["device_mac"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["timestamp_epoch_ms"], name = "index_weight_records_timestamp"),
        Index(value = ["device_mac"], name = "index_weight_records_device_mac")
    ]
)
data class WeightRecordEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "device_mac")
    val deviceMac: String?,
    @ColumnInfo(name = "weight_kg")
    val weightKg: Float,
    val bmi: Float?,
    @ColumnInfo(name = "timestamp_epoch_ms")
    val timestampEpochMs: Long,
    val source: String,
    @ColumnInfo(name = "is_stabilized")
    val isStabilized: Boolean,
    val note: String
)
