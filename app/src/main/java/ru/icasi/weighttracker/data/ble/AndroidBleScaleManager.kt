package ru.icasi.weighttracker.data.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.icasi.weighttracker.domain.model.ConnectionState
import ru.icasi.weighttracker.domain.model.DiscoveredScaleDevice
import ru.icasi.weighttracker.domain.model.ScaleMeasurement
import ru.icasi.weighttracker.domain.model.ScaleProtocolType
import java.util.UUID

/**
 * Реализация подключения к физическим напольным BLE-весам через Android BluetoothGatt API.
 */
class AndroidBleScaleManager(
    private val context: Context,
    private val parserRegistry: ScalePacketParserRegistry = ScalePacketParserRegistry()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<DiscoveredScaleDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<DiscoveredScaleDevice>> = _discoveredDevices.asStateFlow()

    private val _measurements = MutableSharedFlow<ScaleMeasurement>(extraBufferCapacity = 16)
    val measurements: SharedFlow<ScaleMeasurement> = _measurements.asSharedFlow()

    private val foundMap = linkedMapOf<String, DiscoveredScaleDevice>()
    private var activeGatt: BluetoothGatt? = null
    private var scanTimeoutJob: Job? = null
    private var isScanning = false

    fun isBluetoothSupported(): Boolean = bluetoothAdapter != null

    fun isBluetoothEnabled(): Boolean = bluetoothAdapter?.isEnabled == true

    private fun hasScanPermission(): Boolean = hasBleScanPermission(context)

    private fun hasConnectPermission(): Boolean = hasBleConnectPermission(context)

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            handleScanResult(result)
        }

        override fun onBatchScanResults(results: List<ScanResult>) {
            results.forEach(::handleScanResult)
        }

        override fun onScanFailed(errorCode: Int) {
            isScanning = false
            _connectionState.value = ConnectionState.Error(
                "Ошибка сканирования BLE (код $errorCode)"
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun handleScanResult(result: ScanResult) {
        val device = result.device ?: return
        val address = device.address ?: return
        val advertisedName = if (hasConnectPermission()) {
            device.name ?: result.scanRecord?.deviceName
        } else {
            result.scanRecord?.deviceName
        }
        val serviceUuids = result.scanRecord?.serviceUuids?.map { it.uuid }.orEmpty()
        val item = buildDiscoveredDevice(
            address = address,
            advertisedName = advertisedName,
            rssi = result.rssi,
            serviceUuids = serviceUuids
        )
        foundMap[address] = item
        _discoveredDevices.value = foundMap.values
            .sortedWith(compareByDescending<DiscoveredScaleDevice> { it.isSupportedScale }.thenByDescending { it.rssi })
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        val adapter = bluetoothAdapter
        if (adapter == null) {
            _connectionState.value = ConnectionState.Error("Устройство не поддерживает Bluetooth")
            return
        }
        if (!adapter.isEnabled) {
            _connectionState.value = ConnectionState.Error("Включите Bluetooth для поиска весов")
            return
        }
        if (!hasScanPermission()) {
            _connectionState.value = ConnectionState.Error("Не выдано разрешение на сканирование Bluetooth")
            return
        }
        val scanner = adapter.bluetoothLeScanner
        if (scanner == null) {
            _connectionState.value = ConnectionState.Error("BLE-сканер недоступен")
            return
        }
        stopScanInternal()
        foundMap.clear()
        _discoveredDevices.value = emptyList()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        try {
            scanner.startScan(null, settings, scanCallback)
            isScanning = true
            _connectionState.value = ConnectionState.Scanning
            scanTimeoutJob = scope.launch {
                delay(SCAN_TIMEOUT_MS)
                stopScan()
            }
        } catch (ex: SecurityException) {
            _connectionState.value = ConnectionState.Error("Нет доступа к Bluetooth: ${ex.message}")
        }
    }

    fun stopScan() {
        stopScanInternal()
        if (_connectionState.value is ConnectionState.Scanning) {
            _connectionState.value = ConnectionState.Disconnected
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopScanInternal() {
        scanTimeoutJob?.cancel()
        scanTimeoutJob = null
        if (!isScanning) return
        isScanning = false
        if (!hasScanPermission()) return
        try {
            bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
        } catch (_: SecurityException) {
            // Игнорируем, если разрешение было отозвано в процессе сканирования
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(device: DiscoveredScaleDevice) {
        val adapter = bluetoothAdapter ?: run {
            _connectionState.value = ConnectionState.Error("Bluetooth недоступен")
            return
        }
        if (!hasConnectPermission()) {
            _connectionState.value = ConnectionState.Error("Не выдано разрешение на подключение Bluetooth")
            return
        }
        stopScanInternal()
        closeActiveGatt()
        _connectionState.value = ConnectionState.Connecting(device.name)
        try {
            val remoteDevice = adapter.getRemoteDevice(device.macAddress)
            activeGatt = remoteDevice.connectGatt(
                context,
                false,
                createGattCallback(device.name, device.macAddress),
                android.bluetooth.BluetoothDevice.TRANSPORT_LE
            )
        } catch (ex: IllegalArgumentException) {
            _connectionState.value = ConnectionState.Error("Неверный MAC-адрес: ${ex.message}")
        } catch (ex: SecurityException) {
            _connectionState.value = ConnectionState.Error("Нет разрешения на подключение: ${ex.message}")
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        stopScanInternal()
        closeActiveGatt()
        _connectionState.value = ConnectionState.Disconnected
    }

    fun clearError() {
        if (_connectionState.value is ConnectionState.Error) {
            _connectionState.value = ConnectionState.Disconnected
        }
    }

    @SuppressLint("MissingPermission")
    private fun closeActiveGatt() {
        val gatt = activeGatt ?: return
        activeGatt = null
        try {
            if (hasConnectPermission()) {
                gatt.disconnect()
                gatt.close()
            }
        } catch (_: SecurityException) {
            // Ресурсы освобождены системой
        }
    }

    private fun createGattCallback(deviceName: String, macAddress: String): BluetoothGattCallback =
        object : BluetoothGattCallback() {
            @SuppressLint("MissingPermission")
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_DISCONNECTED) {
                    closeActiveGatt()
                    _connectionState.value = ConnectionState.Error(
                        "Соединение разорвано (GATT статус $status)"
                    )
                    return
                }
                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        _connectionState.value = ConnectionState.Connected(deviceName, macAddress)
                        if (hasConnectPermission()) {
                            gatt.discoverServices()
                        }
                    }

                    BluetoothProfile.STATE_DISCONNECTED -> {
                        closeActiveGatt()
                        _connectionState.value = ConnectionState.Disconnected
                    }
                }
            }

            @SuppressLint("MissingPermission")
            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    _connectionState.value = ConnectionState.Error("Не удалось получить сервисы весов")
                    return
                }
                val targetChar = findWeightCharacteristic(gatt)
                if (targetChar == null) {
                    _connectionState.value = ConnectionState.Error(
                        "Весы не поддерживают стандартные BLE-сервисы (0x181D / 0x181B)"
                    )
                    return
                }
                enableCharacteristicSubscription(gatt, targetChar)
            }

            @Deprecated("Deprecated in API 33")
            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic
            ) {
                @Suppress("DEPRECATION")
                val bytes = characteristic.value ?: return
                onWeightPayloadReceived(characteristic.uuid, bytes, macAddress, deviceName)
            }

            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray
            ) {
                onWeightPayloadReceived(characteristic.uuid, value, macAddress, deviceName)
            }
        }

    @SuppressLint("MissingPermission")
    private fun enableCharacteristicSubscription(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic
    ) {
        if (!hasConnectPermission()) return
        gatt.setCharacteristicNotification(characteristic, true)
        val descriptor = characteristic.getDescriptor(BleConstants.CCCD_DESCRIPTOR_UUID) ?: return
        val supportsIndication =
            (characteristic.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
        val payload = if (supportsIndication) {
            BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
        } else {
            BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeDescriptor(descriptor, payload)
        } else {
            @Suppress("DEPRECATION")
            descriptor.value = payload
            @Suppress("DEPRECATION")
            gatt.writeDescriptor(descriptor)
        }
    }

    private fun onWeightPayloadReceived(
        characteristicUuid: UUID,
        bytes: ByteArray,
        macAddress: String,
        deviceName: String
    ) {
        val parsed = parserRegistry.parse(characteristicUuid, bytes, macAddress, deviceName) ?: return
        _connectionState.value = ConnectionState.Measuring(deviceName, macAddress, parsed)
        _measurements.tryEmit(parsed)
    }
}

private const val SCAN_TIMEOUT_MS = 12_000L
private val SCALE_KEYWORDS = listOf("scale", "mi scale", "miscale", "yunmai", "picooc", "okok", "вес", "asi")

private fun hasBleScanPermission(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
            PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    }

private fun hasBleConnectPermission(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED
    } else {
        true
    }

private fun detectProtocolType(uuids: List<UUID>): ScaleProtocolType = when {
    BleConstants.WEIGHT_SCALE_SERVICE_UUID in uuids -> ScaleProtocolType.WSS_0x181D
    BleConstants.BODY_COMPOSITION_SERVICE_UUID in uuids -> ScaleProtocolType.BCS_0x181B
    else -> ScaleProtocolType.UNKNOWN
}

private fun buildDiscoveredDevice(
    address: String,
    advertisedName: String?,
    rssi: Int,
    serviceUuids: List<UUID>
): DiscoveredScaleDevice {
    val protocolType = detectProtocolType(serviceUuids)
    val isScaleName = advertisedName.orEmpty().lowercase().let { name ->
        SCALE_KEYWORDS.any { keyword -> name.contains(keyword) }
    }
    return DiscoveredScaleDevice(
        macAddress = address,
        name = advertisedName?.takeIf { it.isNotBlank() } ?: "BLE-устройство",
        rssi = rssi,
        protocolType = protocolType,
        isSupportedScale = protocolType != ScaleProtocolType.UNKNOWN || isScaleName
    )
}

private fun findWeightCharacteristic(gatt: BluetoothGatt): BluetoothGattCharacteristic? {
    val wssChar = gatt.getService(BleConstants.WEIGHT_SCALE_SERVICE_UUID)
        ?.getCharacteristic(BleConstants.WEIGHT_MEASUREMENT_CHAR_UUID)
    if (wssChar != null) return wssChar

    return gatt.getService(BleConstants.BODY_COMPOSITION_SERVICE_UUID)
        ?.getCharacteristic(BleConstants.BODY_COMPOSITION_CHAR_UUID)
}
