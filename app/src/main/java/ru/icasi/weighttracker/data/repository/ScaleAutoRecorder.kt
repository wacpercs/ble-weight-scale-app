package ru.icasi.weighttracker.data.repository

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import ru.icasi.weighttracker.data.ble.BleConstants
import ru.icasi.weighttracker.data.ble.ScaleConnectionManager
import ru.icasi.weighttracker.domain.model.MeasurementSource
import ru.icasi.weighttracker.domain.model.ScaleMeasurement
import ru.icasi.weighttracker.domain.model.ScaleProtocolType
import kotlin.math.abs

/**
 * Автоматически фиксирует стабилизированные показания весов в БД,
 * исключая дублирование повторных пакетов одного взвешивания.
 */
class ScaleAutoRecorder(
    private val connectionManager: ScaleConnectionManager,
    private val repository: WeightRepository,
    private val scope: CoroutineScope
) {
    private val _recordedEvents = MutableSharedFlow<ScaleMeasurement>(extraBufferCapacity = 8)
    val recordedEvents: SharedFlow<ScaleMeasurement> = _recordedEvents.asSharedFlow()

    private var lastSavedMac: String? = null
    private var lastSavedWeightKg: Float? = null
    private var lastSavedTimeMs: Long = 0L

    fun start() {
        scope.launch {
            connectionManager.measurements.collect { measurement ->
                handleMeasurement(measurement)
            }
        }
    }

    internal suspend fun handleMeasurement(measurement: ScaleMeasurement): Boolean {
        val isOverload = measurement.telemetry?.isOverload == true
        val belowMinWeight = measurement.weightKg < BleConstants.MIN_VALID_WEIGHT_KG
        if (!measurement.isStabilized || isOverload || belowMinWeight) {
            return false
        }
        val previousWeight = lastSavedWeightKg
        val withinDedupWindow = (measurement.timestampEpochMs - lastSavedTimeMs) < DEDUP_WINDOW_MS
        val sameReading = lastSavedMac == measurement.deviceMac &&
            previousWeight != null &&
            abs(previousWeight - measurement.weightKg) < WEIGHT_EPSILON_KG
        if (withinDedupWindow && sameReading) {
            return false
        }

        lastSavedMac = measurement.deviceMac
        lastSavedWeightKg = measurement.weightKg
        lastSavedTimeMs = measurement.timestampEpochMs

        val protocol = when (measurement.source) {
            MeasurementSource.SIMULATOR -> ScaleProtocolType.SIMULATOR
            MeasurementSource.BLE -> resolveProtocolForDevice(measurement.deviceMac, measurement.telemetry != null)
            MeasurementSource.MANUAL -> ScaleProtocolType.UNKNOWN
        }
        repository.saveScaleMeasurement(
            measurement = measurement,
            protocolType = protocol,
            rssi = BleConstants.DEMO_SCALE_RSSI
        )
        _recordedEvents.tryEmit(measurement)
        return true
    }

    private fun resolveProtocolForDevice(mac: String, hasPv26kTelemetry: Boolean): ScaleProtocolType {
        val sppMatch = connectionManager.pairedClassicDevices.value.firstOrNull { it.macAddress == mac }
        if (sppMatch != null) return sppMatch.protocolType

        val discovered = connectionManager.discoveredDevices.value.firstOrNull { it.macAddress == mac }
        val known = discovered?.protocolType?.takeIf { it != ScaleProtocolType.UNKNOWN }
        return known ?: if (hasPv26kTelemetry) ScaleProtocolType.PV26K_BLE_UART else ScaleProtocolType.WSS_0x181D
    }

    private companion object {
        const val DEDUP_WINDOW_MS = 10_000L
        const val WEIGHT_EPSILON_KG = 0.05f
    }
}
