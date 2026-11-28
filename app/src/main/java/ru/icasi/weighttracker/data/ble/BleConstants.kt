package ru.icasi.weighttracker.data.ble

import java.util.UUID

/**
 * Константы UUID Bluetooth SIG, BLE UART, Bluetooth Classic SPP и границы валидации.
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

    // Nordic UART Service (NUS) для BLE UART мостов
    val NUS_SERVICE_UUID: UUID =
        UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
    val NUS_RX_CHAR_UUID: UUID =
        UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")
    val NUS_TX_CHAR_UUID: UUID =
        UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")

    // HM-10 / JDY / SPP-over-BLE прозрачный UART
    val HM10_SERVICE_UUID: UUID =
        UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb")
    val HM10_CHAR_UUID: UUID =
        UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb")

    val CCCD_DESCRIPTOR_UUID: UUID =
        UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    // Bluetooth Classic Serial Port Profile (RFCOMM)
    val SPP_SERIAL_UUID: UUID =
        UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")

    const val SI_WEIGHT_RESOLUTION_KG = 0.005f
    const val IMPERIAL_WEIGHT_RESOLUTION_LB = 0.01f
    const val LB_TO_KG_FACTOR = 0.45359237f
    const val INVALID_UINT16_VALUE = 0xFFFF

    const val MIN_VALID_WEIGHT_KG = 5.0f
    const val MAX_VALID_WEIGHT_KG = 350.0f

    const val DEMO_SCALE_MAC = "DEMO-ASI-PV26K-01"
    const val DEMO_SCALE_NAME = "ИЦ АСИ ПВ-26К (Демо)"
    const val DEMO_SCALE_RSSI = -48
}
