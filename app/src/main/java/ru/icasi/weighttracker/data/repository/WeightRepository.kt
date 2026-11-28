package ru.icasi.weighttracker.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.icasi.weighttracker.data.ble.BleConstants
import ru.icasi.weighttracker.data.local.ScaleDeviceDao
import ru.icasi.weighttracker.data.local.UserProfileDao
import ru.icasi.weighttracker.data.local.WeightRecordDao
import ru.icasi.weighttracker.data.local.toDomain
import ru.icasi.weighttracker.data.local.toEntity
import ru.icasi.weighttracker.domain.model.MeasurementSource
import ru.icasi.weighttracker.domain.model.ScaleDevice
import ru.icasi.weighttracker.domain.model.ScaleMeasurement
import ru.icasi.weighttracker.domain.model.ScaleProtocolType
import ru.icasi.weighttracker.domain.model.UserProfile
import ru.icasi.weighttracker.domain.model.WeightRecord
import ru.icasi.weighttracker.domain.usecase.BmiCalculator
import kotlin.math.sin

private const val MILLIS_PER_DAY = 86_400_000L

/**
 * Единый репозиторий приложения для работы с профилем, устройствами и историей взвешиваний.
 */
class WeightRepository(
    private val userProfileDao: UserProfileDao,
    private val scaleDeviceDao: ScaleDeviceDao,
    private val weightRecordDao: WeightRecordDao
) {
    fun observeProfile(): Flow<UserProfile> =
        userProfileDao.observeProfile().map { it?.toDomain() ?: UserProfile() }

    fun observeDevices(): Flow<List<ScaleDevice>> =
        scaleDeviceDao.observeDevices().map { list -> list.map { it.toDomain() } }

    fun observeWeightRecords(): Flow<List<WeightRecord>> =
        weightRecordDao.observeAllDesc().map { list -> list.map { it.toDomain() } }

    suspend fun getAllRecordsOnce(): List<WeightRecord> =
        weightRecordDao.getAllDescOnce().map { it.toDomain() }

    suspend fun ensureDefaultProfile() {
        if (userProfileDao.getProfileOnce() == null) {
            userProfileDao.upsert(UserProfile().toEntity())
        }
    }

    suspend fun saveProfile(profile: UserProfile) {
        userProfileDao.upsert(profile.copy(updatedAtEpochMs = System.currentTimeMillis()).toEntity())
    }

    /**
     * Сохраняет измерение от физических или виртуальных BLE-весов, обновляя профиль устройства и ИМТ.
     */
    suspend fun saveScaleMeasurement(
        measurement: ScaleMeasurement,
        protocolType: ScaleProtocolType,
        rssi: Int = BleConstants.DEMO_SCALE_RSSI,
        note: String = ""
    ): Long {
        val device = ScaleDevice(
            macAddress = measurement.deviceMac,
            name = measurement.deviceName,
            protocolType = protocolType,
            lastRssi = rssi,
            lastConnectedAtEpochMs = measurement.timestampEpochMs
        )
        scaleDeviceDao.upsert(device.toEntity())

        val profile = userProfileDao.getProfileOnce()?.toDomain() ?: UserProfile()
        val bmi = BmiCalculator.calculate(measurement.weightKg, profile.heightCm)?.value

        val record = WeightRecord(
            deviceMac = measurement.deviceMac,
            weightKg = measurement.weightKg,
            bmi = bmi,
            timestampEpochMs = measurement.timestampEpochMs,
            source = measurement.source,
            isStabilized = measurement.isStabilized,
            note = note
        )
        return weightRecordDao.insert(record.toEntity())
    }

    /**
     * Сохраняет измерение, введённое пользователем вручную.
     */
    suspend fun saveManualMeasurement(
        weightKg: Float,
        note: String = "",
        timestampEpochMs: Long = System.currentTimeMillis()
    ): Long {
        val profile = userProfileDao.getProfileOnce()?.toDomain() ?: UserProfile()
        val bmi = BmiCalculator.calculate(weightKg, profile.heightCm)?.value
        val record = WeightRecord(
            deviceMac = null,
            weightKg = weightKg,
            bmi = bmi,
            timestampEpochMs = timestampEpochMs,
            source = MeasurementSource.MANUAL,
            isStabilized = true,
            note = note
        )
        return weightRecordDao.insert(record.toEntity())
    }

    suspend fun restoreRecord(record: WeightRecord): Long =
        weightRecordDao.insert(record.toEntity())

    suspend fun updateNote(recordId: Long, note: String) {
        weightRecordDao.updateNote(recordId, note.trim())
    }

    suspend fun deleteRecord(recordId: Long) {
        weightRecordDao.deleteById(recordId)
    }

    suspend fun clearAllRecords() {
        weightRecordDao.deleteAll()
    }

    /**
     * Наполняет базу данных демонстрационным набором за последние 30 суток (для тестирования графика).
     */
    suspend fun seedDemoDataset(nowMs: Long = System.currentTimeMillis()) {
        val profile = userProfileDao.getProfileOnce()?.toDomain() ?: UserProfile()
        if (userProfileDao.getProfileOnce() == null) {
            userProfileDao.upsert(profile.toEntity())
        }

        val demoDevices = listOf(
            ScaleDevice(
                macAddress = BleConstants.DEMO_SCALE_MAC,
                name = BleConstants.DEMO_SCALE_NAME,
                protocolType = ScaleProtocolType.SIMULATOR,
                lastRssi = BleConstants.DEMO_SCALE_RSSI,
                lastConnectedAtEpochMs = nowMs
            ),
            ScaleDevice(
                macAddress = "A4:C1:38:10:22:01",
                name = "Mi Smart Scale S2",
                protocolType = ScaleProtocolType.WSS_0x181D,
                lastRssi = -62,
                lastConnectedAtEpochMs = nowMs - 2 * MILLIS_PER_DAY
            )
        )
        scaleDeviceDao.upsertAll(demoDevices.map { it.toEntity() })

        val sampleNotes = listOf(
            "Утреннее взвешивание",
            "После тренировки",
            "",
            "Контрольный замер",
            ""
        )
        val records = (29 downTo 0).map { daysAgo ->
            val step = 29 - daysAgo
            val trendWeight = 79.4f - step * 0.14f + (sin(step.toDouble() * 0.85) * 0.25).toFloat()
            val roundedKg = kotlin.math.round(trendWeight * 10f) / 10f
            val source = when {
                daysAgo % 7 == 0 -> MeasurementSource.MANUAL
                daysAgo % 3 == 0 -> MeasurementSource.BLE
                else -> MeasurementSource.SIMULATOR
            }
            val deviceMac = when (source) {
                MeasurementSource.BLE -> "A4:C1:38:10:22:01"
                MeasurementSource.SIMULATOR -> BleConstants.DEMO_SCALE_MAC
                MeasurementSource.MANUAL -> null
            }
            WeightRecord(
                deviceMac = deviceMac,
                weightKg = roundedKg,
                bmi = BmiCalculator.calculate(roundedKg, profile.heightCm)?.value,
                timestampEpochMs = nowMs - daysAgo * MILLIS_PER_DAY,
                source = source,
                isStabilized = true,
                note = sampleNotes[step % sampleNotes.size]
            )
        }
        weightRecordDao.insertAll(records.map { it.toEntity() })
    }
}
