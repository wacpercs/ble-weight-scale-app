package ru.icasi.weighttracker.domain.model

/**
 * Поддерживаемые протоколы обмена данными с напольными Bluetooth-весами и терминалами.
 */
enum class ScaleProtocolType(val displayLabel: String) {
    WSS_0x181D("BLE WSS (0x181D)"),
    BCS_0x181B("BLE BCS (0x181B)"),
    PV26K_BLE_UART("ПВ-26К (BLE UART)"),
    PV26K_SPP("ПВ-26К (Classic SPP)"),
    SIMULATOR("ПВ-26К (Симулятор)"),
    UNKNOWN("Неизвестный BLE");

    companion object {
        fun fromStored(value: String): ScaleProtocolType =
            entries.firstOrNull { it.name == value } ?: UNKNOWN
    }
}

/**
 * Расширенная телеметрия весового терминала ПВ-26К (брутто, тара, нетто, заряд и индикаторы).
 */
data class Pv26kTelemetry(
    val grossKg: Float,
    val tareKg: Float,
    val netKg: Float,
    val batteryPercent: Int,
    val isOverload: Boolean,
    val isZero: Boolean,
    val isTareActive: Boolean,
    val isHoldActive: Boolean
)

/**
 * Команды управления, отправляемые с приложения (терминала) на весы ПВ-26К.
 */
enum class ScaleCommand(val wireCommand: String, val label: String) {
    REQUEST_WEIGHT("MSV?;", "Запрос"),
    SET_ZERO("SET_ZERO;", "Ноль"),
    SET_TARE("SET_TARE;", "Тара"),
    SET_HOLD("SET_HOLD;", "HOLD"),
    POWER_OFF("PWR_OFF;", "Выкл")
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
 * Обнаруженное или сопряжённое Bluetooth-устройство.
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
    val timestampEpochMs: Long = System.currentTimeMillis(),
    val telemetry: Pv26kTelemetry? = null
)

/**
 * Состояние подключения к напольным весам.
 */
sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Scanning : ConnectionState
    data class Connecting(val deviceName: String) : ConnectionState
    data class Connected(
        val deviceName: String,
        val macAddress: String,
        val supportsCommands: Boolean = false
    ) : ConnectionState
    data class Measuring(
        val deviceName: String,
        val macAddress: String,
        val measurement: ScaleMeasurement,
        val supportsCommands: Boolean = false
    ) : ConnectionState
    data class Error(val message: String) : ConnectionState
}
