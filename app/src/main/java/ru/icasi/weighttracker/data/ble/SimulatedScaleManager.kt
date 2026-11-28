package ru.icasi.weighttracker.data.ble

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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ru.icasi.weighttracker.domain.model.ConnectionState
import ru.icasi.weighttracker.domain.model.DiscoveredScaleDevice
import ru.icasi.weighttracker.domain.model.MeasurementSource
import ru.icasi.weighttracker.domain.model.ScaleCommand
import ru.icasi.weighttracker.domain.model.ScaleMeasurement
import ru.icasi.weighttracker.domain.model.ScaleProtocolType
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Программный симулятор терминала ПВ-26К: генерирует реальные ASCII-кадры протокола
 * `G=...,T=...,N=...,B=...,o,z,t,h,s;\r\n`, декодирует их через [Pv26kProtocolCodec]
 * и обрабатывает терминальные команды (`MSV?;`, `SET_ZERO;`, `SET_TARE;`, `SET_HOLD;`, `PWR_OFF;`).
 */
class SimulatedScaleManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var weighJob: Job? = null
    private val frameBuffer = Pv26kFrameBuffer()

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _measurements = MutableSharedFlow<ScaleMeasurement>(extraBufferCapacity = 32)
    val measurements: SharedFlow<ScaleMeasurement> = _measurements.asSharedFlow()

    private var currentGrossKg = 0f
    private var currentTareKg = 0f
    private var isHoldMode = false
    private var isStableState = true
    private var batteryLevel = DEFAULT_BATTERY_PERCENT

    val demoDevice: DiscoveredScaleDevice = DiscoveredScaleDevice(
        macAddress = BleConstants.DEMO_SCALE_MAC,
        name = BleConstants.DEMO_SCALE_NAME,
        rssi = BleConstants.DEMO_SCALE_RSSI,
        protocolType = ScaleProtocolType.SIMULATOR,
        isSupportedScale = true
    )

    /**
     * Запускает реалистичный цикл подключения и взвешивания по протоколу ПВ-26К.
     */
    fun startWeighIn(referenceWeightKg: Float?) {
        weighJob?.cancel()
        frameBuffer.clear()
        val anchorKg = (referenceWeightKg ?: DEFAULT_BASE_WEIGHT_KG).coerceIn(45f, 150f)
        val drift = (Random.nextFloat() - 0.5f) * 0.6f
        val targetNet = roundToHundredth(anchorKg + drift)
        isHoldMode = false

        weighJob = scope.launch {
            _connectionState.value = ConnectionState.Connecting(demoDevice.name)
            delay(CONNECT_STEP_MS)
            _connectionState.value = ConnectionState.Connected(
                deviceName = demoDevice.name,
                macAddress = demoDevice.macAddress,
                supportsCommands = true
            )
            delay(WAIT_STEP_ON_MS)

            val offsets = floatArrayOf(-2.4f, 0.9f, -0.35f, 0.15f)
            for (offset in offsets) {
                currentGrossKg = roundToHundredth((targetNet + currentTareKg + offset).coerceAtLeast(10f))
                isStableState = false
                emitProtocolFrame()
                delay(TICK_MS)
            }
            currentGrossKg = roundToHundredth(targetNet + currentTareKg)
            isStableState = true
            emitProtocolFrame()
        }
    }

    /**
     * Обрабатывает команды терминала, аналогично реальному прибору ПВ-26К.
     */
    fun handleCommand(command: ScaleCommand) {
        when (command) {
            ScaleCommand.REQUEST_WEIGHT -> emitProtocolFrame()
            ScaleCommand.SET_ZERO -> {
                currentGrossKg = 0f
                currentTareKg = 0f
                isHoldMode = false
                isStableState = true
                emitProtocolFrame()
            }
            ScaleCommand.SET_TARE -> {
                currentTareKg = currentGrossKg
                isStableState = true
                emitProtocolFrame()
            }
            ScaleCommand.SET_HOLD -> {
                isHoldMode = !isHoldMode
                emitProtocolFrame()
            }
            ScaleCommand.POWER_OFF -> disconnect()
        }
    }

    fun disconnect() {
        weighJob?.cancel()
        weighJob = null
        frameBuffer.clear()
        _connectionState.value = ConnectionState.Disconnected
    }

    private fun emitProtocolFrame() {
        val netKg = roundToHundredth(currentGrossKg - currentTareKg)
        val wireString = Pv26kProtocolCodec.formatFrame(
            grossKg = currentGrossKg,
            tareKg = currentTareKg,
            netKg = netKg,
            batteryPercent = batteryLevel,
            isOverload = currentGrossKg > MAX_CAPACITY_KG,
            isZero = kotlin.math.abs(netKg) < ZERO_EPSILON_KG,
            isTare = currentTareKg > ZERO_EPSILON_KG,
            isHold = isHoldMode,
            isStable = isStableState
        )
        val frames = frameBuffer.append(wireString.toByteArray(Charsets.US_ASCII))
        for (frame in frames) {
            val parsed = Pv26kProtocolCodec.parseFrame(
                rawFrame = frame,
                deviceMac = demoDevice.macAddress,
                deviceName = demoDevice.name,
                source = MeasurementSource.SIMULATOR
            ) ?: continue
            _connectionState.value = ConnectionState.Measuring(
                deviceName = demoDevice.name,
                macAddress = demoDevice.macAddress,
                measurement = parsed,
                supportsCommands = true
            )
            _measurements.tryEmit(parsed)
        }
    }

    private fun roundToHundredth(value: Float): Float = (value * 100f).roundToInt() / 100f

    private companion object {
        const val DEFAULT_BASE_WEIGHT_KG = 75.4f
        const val DEFAULT_BATTERY_PERCENT = 92
        const val MAX_CAPACITY_KG = 200f
        const val ZERO_EPSILON_KG = 0.05f
        const val CONNECT_STEP_MS = 400L
        const val WAIT_STEP_ON_MS = 300L
        const val TICK_MS = 400L
    }
}

private enum class ActiveTransport {
    NONE,
    BLE,
    CLASSIC_SPP,
    SIMULATOR
}

/**
 * Объединяет BLE (GATT + BLE UART), Bluetooth Classic SPP и симулятор ПВ-26К.
 */
class CompositeScaleConnectionManager(
    private val bleManager: AndroidBleScaleManager,
    private val sppManager: AndroidClassicSppManager,
    private val simulatedManager: SimulatedScaleManager = SimulatedScaleManager()
) : ScaleConnectionManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    override val discoveredDevices: StateFlow<List<DiscoveredScaleDevice>> = bleManager.discoveredDevices
    override val pairedClassicDevices: StateFlow<List<DiscoveredScaleDevice>> = sppManager.pairedDevices

    private val _measurements = MutableSharedFlow<ScaleMeasurement>(extraBufferCapacity = 32)
    override val measurements: SharedFlow<ScaleMeasurement> = _measurements.asSharedFlow()

    private val _autoPollEnabled = MutableStateFlow(false)
    override val autoPollEnabled: StateFlow<Boolean> = _autoPollEnabled.asStateFlow()

    private val _appendCrLfToCommands = MutableStateFlow(false)
    override val appendCrLfToCommands: StateFlow<Boolean> = _appendCrLfToCommands.asStateFlow()

    private var activeTransport = ActiveTransport.NONE
    private var autoPollJob: Job? = null

    init {
        scope.launch {
            bleManager.connectionState.collect {
                if (activeTransport == ActiveTransport.BLE) _connectionState.value = it
            }
        }
        scope.launch {
            sppManager.connectionState.collect {
                if (activeTransport == ActiveTransport.CLASSIC_SPP) _connectionState.value = it
            }
        }
        scope.launch {
            simulatedManager.connectionState.collect {
                if (activeTransport == ActiveTransport.SIMULATOR) _connectionState.value = it
            }
        }
        scope.launch { bleManager.measurements.collect { _measurements.tryEmit(it) } }
        scope.launch { sppManager.measurements.collect { _measurements.tryEmit(it) } }
        scope.launch { simulatedManager.measurements.collect { _measurements.tryEmit(it) } }
    }

    override fun isBluetoothSupported(): Boolean = bleManager.isBluetoothSupported()

    override fun isBluetoothEnabled(): Boolean = bleManager.isBluetoothEnabled()

    override fun refreshPairedDevices() {
        sppManager.refreshPairedDevices()
    }

    override fun startScan() {
        stopAutoPoll()
        sppManager.disconnect()
        simulatedManager.disconnect()
        activeTransport = ActiveTransport.BLE
        bleManager.startScan()
    }

    override fun stopScan() {
        bleManager.stopScan()
    }

    override fun connect(device: DiscoveredScaleDevice) {
        stopAutoPoll()
        when {
            device.macAddress == BleConstants.DEMO_SCALE_MAC ||
                device.protocolType == ScaleProtocolType.SIMULATOR -> startSimulatedWeighIn(null)

            device.protocolType == ScaleProtocolType.PV26K_SPP -> {
                bleManager.disconnect()
                simulatedManager.disconnect()
                activeTransport = ActiveTransport.CLASSIC_SPP
                sppManager.connect(device)
                restartAutoPollIfNeeded()
            }

            else -> {
                sppManager.disconnect()
                simulatedManager.disconnect()
                activeTransport = ActiveTransport.BLE
                bleManager.connect(device)
                restartAutoPollIfNeeded()
            }
        }
    }

    override fun disconnect() {
        stopAutoPoll()
        activeTransport = ActiveTransport.NONE
        simulatedManager.disconnect()
        sppManager.disconnect()
        bleManager.disconnect()
        _connectionState.value = ConnectionState.Disconnected
    }

    override fun startSimulatedWeighIn(referenceWeightKg: Float?) {
        stopAutoPoll()
        bleManager.disconnect()
        sppManager.disconnect()
        activeTransport = ActiveTransport.SIMULATOR
        simulatedManager.startWeighIn(referenceWeightKg)
    }

    override fun sendCommand(command: ScaleCommand) {
        val bytes = Pv26kProtocolCodec.encodeCommand(command, _appendCrLfToCommands.value)
        when (activeTransport) {
            ActiveTransport.SIMULATOR -> {
                simulatedManager.handleCommand(command)
                if (command == ScaleCommand.POWER_OFF) activeTransport = ActiveTransport.NONE
            }
            ActiveTransport.CLASSIC_SPP -> {
                sppManager.sendBytes(bytes)
                if (command == ScaleCommand.POWER_OFF) disconnect()
            }
            ActiveTransport.BLE -> {
                bleManager.sendCommand(bytes)
                if (command == ScaleCommand.POWER_OFF) disconnect()
            }
            ActiveTransport.NONE -> Unit
        }
    }

    override fun updateCommandSettings(autoPoll: Boolean, appendCrLf: Boolean) {
        _autoPollEnabled.value = autoPoll
        _appendCrLfToCommands.value = appendCrLf
        if (autoPoll) restartAutoPollIfNeeded() else stopAutoPoll()
    }

    override fun clearError() {
        bleManager.clearError()
        sppManager.clearError()
        if (_connectionState.value is ConnectionState.Error) {
            _connectionState.value = ConnectionState.Disconnected
        }
    }

    private fun restartAutoPollIfNeeded() {
        stopAutoPoll()
        if (!_autoPollEnabled.value) return
        autoPollJob = scope.launch {
            while (isActive) {
                delay(AUTO_POLL_INTERVAL_MS)
                val state = _connectionState.value
                val canPoll = (state is ConnectionState.Connected && state.supportsCommands) ||
                    (state is ConnectionState.Measuring && state.supportsCommands)
                if (canPoll) {
                    sendCommand(ScaleCommand.REQUEST_WEIGHT)
                }
            }
        }
    }

    private fun stopAutoPoll() {
        autoPollJob?.cancel()
        autoPollJob = null
    }

    private companion object {
        const val AUTO_POLL_INTERVAL_MS = 500L
    }
}
