package ru.icasi.weighttracker.data.ble

import java.util.UUID

/**
 * Стандартные UUID сервисов, характеристик и дескрипторов Bluetooth SIG для весов,
 * а также константы валидации измерений.
 */
object BleConstants {
    val WEIGHT_SCALE_SERVICE_UUID: UUID =
        UUID.fromString("0000181d-0000-1000-8000-00805f9b34fb")
    val WEIGHT_MEASUREMENT_CHAR_UUID: UUID =
        UUID.fromString("00002a9d-0000-1000-8000-00805f9b34fb")

    val BODY_COMPOSITION_SERVICE_UUID: UUID =
        UUID.fromString("0000181b-0000-1000-8000-00805f9b34fb")
    val BODY_COMPOSITION_CHAR_UUID: UUID =
        UUID.fromString("00002a9c-0000-1000-8000-00805f9b34fb")

    val CCCD_DESCRIPTOR_UUID: UUID =
        UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    const val SI_WEIGHT_RESOLUTION_KG = 0.005f
    const val IMPERIAL_WEIGHT_RESOLUTION_LB = 0.01f
    const val LB_TO_KG_FACTOR = 0.45359237f
    const val INVALID_UINT16_VALUE = 0xFFFF

    const val MIN_VALID_WEIGHT_KG = 5.0f
    const val MAX_VALID_WEIGHT_KG = 350.0f

    const val DEMO_SCALE_MAC = "DEMO-ASI-SCALE-01"
    const val DEMO_SCALE_NAME = "ИЦ АСИ Демо-весы (BLE)"
    const val DEMO_SCALE_RSSI = -48
}
