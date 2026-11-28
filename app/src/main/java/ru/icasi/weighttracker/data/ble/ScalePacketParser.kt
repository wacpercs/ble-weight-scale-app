package ru.icasi.weighttracker.data.ble

import ru.icasi.weighttracker.domain.model.MeasurementSource
import ru.icasi.weighttracker.domain.model.ScaleMeasurement
import java.util.UUID

/**
 * Контракт парсера бинарных пакетов характеристик BLE напольных весов.
 */
interface ScalePacketParser {
    val characteristicUuid: UUID

    /**
     * Разбирает массив байт BLE-характеристики в доменное измерение веса.
     * Возвращает `null`, если пакет повреждён или не содержит валидного веса.
     */
    fun parse(bytes: ByteArray, deviceMac: String, deviceName: String): ScaleMeasurement?
}

internal fun readUInt16Le(bytes: ByteArray, offset: Int): Int {
    val low = bytes[offset].toInt() and 0xFF
    val high = bytes[offset + 1].toInt() and 0xFF
    return (high shl 8) or low
}

internal fun rawWeightToKg(rawValue: Int, isImperial: Boolean): Float? {
    if (rawValue == BleConstants.INVALID_UINT16_VALUE) {
        return null
    }
    val kg = if (isImperial) {
        rawValue * BleConstants.IMPERIAL_WEIGHT_RESOLUTION_LB * BleConstants.LB_TO_KG_FACTOR
    } else {
        rawValue * BleConstants.SI_WEIGHT_RESOLUTION_KG
    }
    return kg.takeIf { it in BleConstants.MIN_VALID_WEIGHT_KG..BleConstants.MAX_VALID_WEIGHT_KG }
}

/**
 * Парсер стандартной характеристики Weight Measurement (0x2A9D) сервиса Weight Scale (0x181D).
 */
class WeightScaleServiceParser : ScalePacketParser {
    override val characteristicUuid: UUID = BleConstants.WEIGHT_MEASUREMENT_CHAR_UUID

    override fun parse(bytes: ByteArray, deviceMac: String, deviceName: String): ScaleMeasurement? {
        if (bytes.size < MIN_PACKET_LENGTH) {
            return null
        }
        val flags = bytes[0].toInt() and 0xFF
        val isImperial = (flags and FLAG_IMPERIAL_UNIT) != 0
        val rawWeight = readUInt16Le(bytes, WEIGHT_OFFSET)
        val weightKg = rawWeightToKg(rawWeight, isImperial) ?: return null

        return ScaleMeasurement(
            weightKg = weightKg,
            isStabilized = true,
            deviceMac = deviceMac,
            deviceName = deviceName,
            source = MeasurementSource.BLE
        )
    }

    private companion object {
        const val MIN_PACKET_LENGTH = 3
        const val FLAG_IMPERIAL_UNIT = 0x01
        const val WEIGHT_OFFSET = 1
    }
}

/**
 * Парсер стандартной характеристики Body Composition Measurement (0x2A9C) сервиса 0x181B.
 */
class BodyCompositionParser : ScalePacketParser {
    override val characteristicUuid: UUID = BleConstants.BODY_COMPOSITION_CHAR_UUID

    override fun parse(bytes: ByteArray, deviceMac: String, deviceName: String): ScaleMeasurement? {
        if (bytes.size < MIN_HEADER_BYTES) {
            return null
        }
        val flags = readUInt16Le(bytes, 0)
        val weightOffset = computeWeightOffset(flags)
        val weightKg = if ((flags and FLAG_WEIGHT_PRESENT) != 0 && weightOffset + TWO_BYTES <= bytes.size) {
            val isImperial = (flags and FLAG_IMPERIAL_UNIT) != 0
            rawWeightToKg(readUInt16Le(bytes, weightOffset), isImperial)
        } else {
            null
        } ?: return null

        return ScaleMeasurement(
            weightKg = weightKg,
            isStabilized = true,
            deviceMac = deviceMac,
            deviceName = deviceName,
            source = MeasurementSource.BLE
        )
    }

    private fun computeWeightOffset(flags: Int): Int {
        var offset = INITIAL_BODY_OFFSET
        if ((flags and FLAG_TIMESTAMP_PRESENT) != 0) offset += TIMESTAMP_BYTES
        if ((flags and FLAG_USER_ID_PRESENT) != 0) offset += USER_ID_BYTES
        for (bitMask in OPTIONAL_TWO_BYTE_FLAGS) {
            if ((flags and bitMask) != 0) {
                offset += TWO_BYTES
            }
        }
        return offset
    }

    private companion object {
        const val MIN_HEADER_BYTES = 4
        const val INITIAL_BODY_OFFSET = 4
        const val TIMESTAMP_BYTES = 7
        const val USER_ID_BYTES = 1
        const val TWO_BYTES = 2

        const val FLAG_IMPERIAL_UNIT = 0x0001
        const val FLAG_TIMESTAMP_PRESENT = 0x0002
        const val FLAG_USER_ID_PRESENT = 0x0004
        const val FLAG_WEIGHT_PRESENT = 0x0400

        val OPTIONAL_TWO_BYTE_FLAGS = intArrayOf(
            0x0008, // Basal Metabolism
            0x0010, // Muscle Percentage
            0x0020, // Muscle Mass
            0x0040, // Fat Free Mass
            0x0080, // Soft Lean Mass
            0x0100, // Body Water Mass
            0x0200 // Impedance
        )
    }
}

/**
 * Реестр парсеров характеристик BLE-весов по UUID.
 */
class ScalePacketParserRegistry(
    parsers: List<ScalePacketParser> = listOf(
        WeightScaleServiceParser(),
        BodyCompositionParser()
    )
) {
    private val byUuid: Map<UUID, ScalePacketParser> = parsers.associateBy { it.characteristicUuid }

    val supportedCharacteristics: Set<UUID>
        get() = byUuid.keys

    fun parse(
        characteristicUuid: UUID,
        bytes: ByteArray,
        deviceMac: String,
        deviceName: String
    ): ScaleMeasurement? = byUuid[characteristicUuid]?.parse(bytes, deviceMac, deviceName)
}
