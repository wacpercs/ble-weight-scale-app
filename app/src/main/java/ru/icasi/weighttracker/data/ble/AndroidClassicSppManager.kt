package ru.icasi.weighttracker.data.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ru.icasi.weighttracker.domain.model.ConnectionState
import ru.icasi.weighttracker.domain.model.DiscoveredScaleDevice
import ru.icasi.weighttracker.domain.model.MeasurementSource
import ru.icasi.weighttracker.domain.model.ScaleMeasurement
import ru.icasi.weighttracker.domain.model.ScaleProtocolType
import java.io.IOException

/**
 * Менеджер подключения к весовым терминалам ПВ-26К по Bluetooth Classic (SPP / RFCOMM).
 */
class AndroidClassicSppManager(
    private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _pairedDevices = MutableStateFlow<List<DiscoveredScaleDevice>>(emptyList())
    val pairedDevices: StateFlow<List<DiscoveredScaleDevice>> = _pairedDevices.asStateFlow()

    private val _measurements = MutableSharedFlow<ScaleMeasurement>(extraBufferCapacity = 32)
    val measurements: SharedFlow<ScaleMeasurement> = _measurements.asSharedFlow()

    private val frameBuffer = Pv26kFrameBuffer()
    private var activeSocket: BluetoothSocket? = null
    private var readerJob: Job? = null

    @SuppressLint("MissingPermission")
    fun refreshPairedDevices() {
        val adapter = bluetoothAdapter ?: run {
            _pairedDevices.value = emptyList()
            return
        }
        if (!hasSppPermission(context)) {
            _pairedDevices.value = emptyList()
            return
        }
        try {
            val bonded = adapter.bondedDevices.orEmpty()
                .filter { it.type != BluetoothDevice.DEVICE_TYPE_LE }
                .map { device ->
                    val name = device.name?.takeIf { it.isNotBlank() } ?: "Bluetooth SPP"
                    DiscoveredScaleDevice(
                        macAddress = device.address,
                        name = name,
                        rssi = 0,
                        protocolType = ScaleProtocolType.PV26K_SPP,
                        isSupportedScale = true
                    )
                }
                .sortedBy { it.name }
            _pairedDevices.value = bonded
        } catch (_: SecurityException) {
            _pairedDevices.value = emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(device: DiscoveredScaleDevice) {
        val adapter = bluetoothAdapter ?: run {
            _connectionState.value = ConnectionState.Error("Bluetooth недоступен")
            return
        }
        if (!adapter.isEnabled) {
            _connectionState.value = ConnectionState.Error("Включите Bluetooth для подключения к ПВ-26К")
            return
        }
        if (!hasSppPermission(context)) {
            _connectionState.value = ConnectionState.Error("Не выдано разрешение на подключение Bluetooth")
            return
        }
        disconnect()
        _connectionState.value = ConnectionState.Connecting(device.name)
        frameBuffer.clear()

        readerJob = scope.launch {
            runSppSession(adapter, device)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun runSppSession(adapter: BluetoothAdapter, device: DiscoveredScaleDevice) {
        try {
            val btDevice = adapter.getRemoteDevice(device.macAddress)
            if (adapter.isDiscovering) {
                adapter.cancelDiscovery()
            }
            val socket = btDevice.createRfcommSocketToServiceRecord(BleConstants.SPP_SERIAL_UUID)
            activeSocket = socket
            socket.connect()
            _connectionState.value = ConnectionState.Connected(
                deviceName = device.name,
                macAddress = device.macAddress,
                supportsCommands = true
            )
            readLoop(socket, device)
        } catch (ex: IOException) {
            closeSocketQuietly()
            _connectionState.value = ConnectionState.Error("Ошибка SPP-соединения: ${ex.message ?: "сбой канала"}")
        } catch (ex: SecurityException) {
            closeSocketQuietly()
            _connectionState.value = ConnectionState.Error("Нет разрешения Bluetooth: ${ex.message}")
        } catch (ex: IllegalArgumentException) {
            closeSocketQuietly()
            _connectionState.value = ConnectionState.Error("Некорректный адрес устройства: ${ex.message}")
        }
    }

    private fun readLoop(socket: BluetoothSocket, device: DiscoveredScaleDevice) {
        val input = socket.inputStream
        val chunk = ByteArray(READ_BUFFER_SIZE)
        while (scope.isActive && socket.isConnected) {
            val bytesRead = input.read(chunk)
            if (bytesRead <= 0) break
            val slice = chunk.copyOf(bytesRead)
            val frames = frameBuffer.append(slice)
            for (frame in frames) {
                val parsed = Pv26kProtocolCodec.parseFrame(
                    rawFrame = frame,
                    deviceMac = device.macAddress,
                    deviceName = device.name,
                    source = MeasurementSource.BLE
                ) ?: continue
                _connectionState.value = ConnectionState.Measuring(
                    deviceName = device.name,
                    macAddress = device.macAddress,
                    measurement = parsed,
                    supportsCommands = true
                )
                _measurements.tryEmit(parsed)
            }
        }
        closeSocketQuietly()
        if (_connectionState.value !is ConnectionState.Error) {
            _connectionState.value = ConnectionState.Disconnected
        }
    }

    fun sendBytes(bytes: ByteArray): Boolean {
        val socket = activeSocket ?: return false
        if (!socket.isConnected) return false
        scope.launch {
            try {
                socket.outputStream.write(bytes)
                socket.outputStream.flush()
            } catch (ex: IOException) {
                _connectionState.value = ConnectionState.Error("Не удалось отправить команду: ${ex.message}")
            }
        }
        return true
    }

    fun disconnect() {
        readerJob?.cancel()
        readerJob = null
        closeSocketQuietly()
        frameBuffer.clear()
        if (_connectionState.value !is ConnectionState.Disconnected) {
            _connectionState.value = ConnectionState.Disconnected
        }
    }

    fun clearError() {
        if (_connectionState.value is ConnectionState.Error) {
            _connectionState.value = ConnectionState.Disconnected
        }
    }

    private fun closeSocketQuietly() {
        val socket = activeSocket ?: return
        activeSocket = null
        try {
            socket.close()
        } catch (_: IOException) {
            // Сокет уже закрыт
        }
    }
}

private const val READ_BUFFER_SIZE = 256

private fun hasSppPermission(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) ==
            PackageManager.PERMISSION_GRANTED
    }
