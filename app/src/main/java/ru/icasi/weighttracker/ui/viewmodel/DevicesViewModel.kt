package ru.icasi.weighttracker.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import ru.icasi.weighttracker.data.ble.BleConstants
import ru.icasi.weighttracker.data.ble.ScaleConnectionManager
import ru.icasi.weighttracker.data.repository.WeightRepository
import ru.icasi.weighttracker.domain.model.ConnectionState
import ru.icasi.weighttracker.domain.model.DiscoveredScaleDevice
import ru.icasi.weighttracker.domain.model.ScaleDevice
import ru.icasi.weighttracker.domain.model.ScaleProtocolType

data class DevicesUiState(
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val discoveredDevices: List<DiscoveredScaleDevice> = emptyList(),
    val pairedClassicDevices: List<DiscoveredScaleDevice> = emptyList(),
    val savedDevices: List<ScaleDevice> = emptyList(),
    val showOnlySupportedScales: Boolean = false,
    val bluetoothSupported: Boolean = true,
    val bluetoothEnabled: Boolean = false
)

/**
 * ViewModel экрана сканирования BLE-весов, сопряжённых Bluetooth SPP и управления подключением.
 */
class DevicesViewModel(
    private val repository: WeightRepository,
    private val connectionManager: ScaleConnectionManager
) : ViewModel() {

    private val filterOnlySupported = MutableStateFlow(false)
    private val adapterRefreshTrigger = MutableStateFlow(0)

    init {
        connectionManager.refreshPairedDevices()
    }

    val uiState: StateFlow<DevicesUiState> = combine(
        connectionManager.connectionState,
        connectionManager.discoveredDevices,
        connectionManager.pairedClassicDevices,
        repository.observeDevices(),
        filterOnlySupported,
        adapterRefreshTrigger
    ) { values ->
        val connState = values[0] as ConnectionState
        @Suppress("UNCHECKED_CAST")
        val discovered = values[1] as List<DiscoveredScaleDevice>
        @Suppress("UNCHECKED_CAST")
        val paired = values[2] as List<DiscoveredScaleDevice>
        @Suppress("UNCHECKED_CAST")
        val saved = values[3] as List<ScaleDevice>
        val onlySupported = values[4] as Boolean
        val filtered = if (onlySupported) {
            discovered.filter { it.isSupportedScale }
        } else {
            discovered
        }
        DevicesUiState(
            connectionState = connState,
            discoveredDevices = filtered,
            pairedClassicDevices = paired,
            savedDevices = saved,
            showOnlySupportedScales = onlySupported,
            bluetoothSupported = connectionManager.isBluetoothSupported(),
            bluetoothEnabled = connectionManager.isBluetoothEnabled()
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = DevicesUiState(
            bluetoothSupported = connectionManager.isBluetoothSupported(),
            bluetoothEnabled = connectionManager.isBluetoothEnabled()
        )
    )

    fun refreshBluetoothState() {
        connectionManager.refreshPairedDevices()
        adapterRefreshTrigger.value += 1
    }

    fun toggleFilterOnlySupported(onlySupported: Boolean) {
        filterOnlySupported.value = onlySupported
    }

    fun startScan() {
        refreshBluetoothState()
        connectionManager.startScan()
    }

    fun stopScan() {
        connectionManager.stopScan()
    }

    fun connectToDiscovered(device: DiscoveredScaleDevice) {
        connectionManager.connect(device)
    }

    fun connectToSaved(device: ScaleDevice) {
        if (device.macAddress == BleConstants.DEMO_SCALE_MAC ||
            device.protocolType == ScaleProtocolType.SIMULATOR
        ) {
            startDemoWeighIn()
            return
        }
        connectionManager.connect(
            DiscoveredScaleDevice(
                macAddress = device.macAddress,
                name = device.name,
                rssi = device.lastRssi,
                protocolType = device.protocolType,
                isSupportedScale = true
            )
        )
    }

    fun startDemoWeighIn() {
        connectionManager.startSimulatedWeighIn(null)
    }

    fun disconnect() {
        connectionManager.disconnect()
    }

    fun clearError() {
        connectionManager.clearError()
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
