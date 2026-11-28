package ru.icasi.weighttracker.data.ble

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import ru.icasi.weighttracker.domain.model.ConnectionState
import ru.icasi.weighttracker.domain.model.DiscoveredScaleDevice
import ru.icasi.weighttracker.domain.model.ScaleCommand
import ru.icasi.weighttracker.domain.model.ScaleMeasurement

/**
 * Контракт менеджера подключения к напольным весам (BLE GATT, BLE UART, Classic SPP и симулятор).
 */
interface ScaleConnectionManager {
    val connectionState: StateFlow<ConnectionState>
    val discoveredDevices: StateFlow<List<DiscoveredScaleDevice>>
    val pairedClassicDevices: StateFlow<List<DiscoveredScaleDevice>>
    val measurements: SharedFlow<ScaleMeasurement>
    val autoPollEnabled: StateFlow<Boolean>
    val appendCrLfToCommands: StateFlow<Boolean>

    fun isBluetoothSupported(): Boolean
    fun isBluetoothEnabled(): Boolean

    fun refreshPairedDevices()
    fun startScan()
    fun stopScan()
    fun connect(device: DiscoveredScaleDevice)
    fun disconnect()
    fun startSimulatedWeighIn(referenceWeightKg: Float?)
    fun sendCommand(command: ScaleCommand)
    fun updateCommandSettings(autoPoll: Boolean, appendCrLf: Boolean)
    fun clearError()
}
