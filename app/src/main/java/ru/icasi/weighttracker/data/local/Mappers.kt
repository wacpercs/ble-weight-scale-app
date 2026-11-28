package ru.icasi.weighttracker.data.local

import ru.icasi.weighttracker.domain.model.MeasurementSource
import ru.icasi.weighttracker.domain.model.ScaleDevice
import ru.icasi.weighttracker.domain.model.ScaleProtocolType
import ru.icasi.weighttracker.domain.model.UserProfile
import ru.icasi.weighttracker.domain.model.WeightRecord
import ru.icasi.weighttracker.domain.model.WeightUnit

fun UserProfileEntity.toDomain(): UserProfile = UserProfile(
    id = id,
    name = name,
    heightCm = heightCm,
    targetWeightKg = targetWeightKg,
    unit = WeightUnit.fromStored(unit),
    updatedAtEpochMs = updatedAtEpochMs
)

fun UserProfile.toEntity(): UserProfileEntity = UserProfileEntity(
    id = id,
    name = name,
    heightCm = heightCm,
    targetWeightKg = targetWeightKg,
    unit = unit.name,
    updatedAtEpochMs = updatedAtEpochMs
)

fun ScaleDeviceEntity.toDomain(): ScaleDevice = ScaleDevice(
    macAddress = macAddress,
    name = name,
    protocolType = ScaleProtocolType.fromStored(protocolType),
    lastRssi = lastRssi,
    lastConnectedAtEpochMs = lastConnectedAtEpochMs
)

fun ScaleDevice.toEntity(): ScaleDeviceEntity = ScaleDeviceEntity(
    macAddress = macAddress,
    name = name,
    protocolType = protocolType.name,
    lastRssi = lastRssi,
    lastConnectedAtEpochMs = lastConnectedAtEpochMs
)

fun WeightRecordEntity.toDomain(): WeightRecord = WeightRecord(
    id = id,
    deviceMac = deviceMac,
    weightKg = weightKg,
    bmi = bmi,
    timestampEpochMs = timestampEpochMs,
    source = MeasurementSource.fromStored(source),
    isStabilized = isStabilized,
    note = note
)

fun WeightRecord.toEntity(): WeightRecordEntity = WeightRecordEntity(
    id = id,
    deviceMac = deviceMac,
    weightKg = weightKg,
    bmi = bmi,
    timestampEpochMs = timestampEpochMs,
    source = source.name,
    isStabilized = isStabilized,
    note = note
)
