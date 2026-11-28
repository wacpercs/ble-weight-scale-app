package ru.icasi.weighttracker.domain.model

/**
 * Поддерживаемые протоколы обмена данными с напольными Bluetooth-весами.
 */
enum class ScaleProtocolType(val displayLabel: String) {
    WSS_0x181D("BLE WSS (0x181D)"),
    BCS_0x181B("BLE BCS (0x181B)"),
    SIMULATOR("Симулятор BLE"),
    UNKNOWN("Неизвестный BLE");

    companion object {
        fun fromStored(value: String): ScaleProtocolType =
            entries.firstOrNull { it.name == value } ?: UNKNOWN
    }
}

/**
 * Сохранённое или сопряжённое устройство напольных весов.
 */
data class ScaleDevice(
    val macAddress: String,
    val name: String,
    val protocolType: ScaleProtocolType,
    val lastRssi: Int,
    val lastConnectedAtEpochMs: Long
)

/**
 * Обнаруженное при BLE-сканировании устройство.
 */
data class DiscoveredScaleDevice(
    val macAddress: String,
    val name: String,
    val rssi: Int,
    val protocolType: ScaleProtocolType,
    val isSupportedScale: Boolean
)

/**
 * Текущее измерение, полученное от подключённых или виртуальных весов.
 */
data class ScaleMeasurement(
    val weightKg: Float,
    val isStabilized: Boolean,
    val deviceMac: String,
    val deviceName: String,
    val source: MeasurementSource,
    val timestampEpochMs: Long = System.currentTimeMillis()
)

/**
 * Состояние подключения к напольным весам.
 */
sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Scanning : ConnectionState
    data class Connecting(val deviceName: String) : ConnectionState
    data class Connected(val deviceName: String, val macAddress: String) : ConnectionState
    data class Measuring(
        val deviceName: String,
        val macAddress: String,
        val measurement: ScaleMeasurement
    ) : ConnectionState
    data class Error(val message: String) : ConnectionState
}
