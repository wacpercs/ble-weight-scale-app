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
import kotlinx.coroutines.launch
import ru.icasi.weighttracker.domain.model.ConnectionState
import ru.icasi.weighttracker.domain.model.DiscoveredScaleDevice
import ru.icasi.weighttracker.domain.model.MeasurementSource
import ru.icasi.weighttracker.domain.model.ScaleMeasurement
import ru.icasi.weighttracker.domain.model.ScaleProtocolType
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Программный симулятор напольных BLE-весов для отладки и демонстрации без физического устройства.
 */
class SimulatedScaleManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var weighJob: Job? = null

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _measurements = MutableSharedFlow<ScaleMeasurement>(extraBufferCapacity = 16)
    val measurements: SharedFlow<ScaleMeasurement> = _measurements.asSharedFlow()

    val demoDevice: DiscoveredScaleDevice = DiscoveredScaleDevice(
        macAddress = BleConstants.DEMO_SCALE_MAC,
        name = BleConstants.DEMO_SCALE_NAME,
        rssi = BleConstants.DEMO_SCALE_RSSI,
        protocolType = ScaleProtocolType.SIMULATOR,
        isSupportedScale = true
    )

    /**
     * Запускает реалистичный цикл подключения и стабилизации веса (4 промежуточных кадра + финальный).
     */
    fun startWeighIn(referenceWeightKg: Float?) {
        weighJob?.cancel()
        val anchorKg = (referenceWeightKg ?: DEFAULT_BASE_WEIGHT_KG).coerceIn(45f, 150f)
        val drift = (Random.nextFloat() - 0.5f) * 0.6f
        val targetFinal = roundToTenth(anchorKg + drift)

        weighJob = scope.launch {
            _connectionState.value = ConnectionState.Connecting(demoDevice.name)
            delay(CONNECT_STEP_MS)
            _connectionState.value = ConnectionState.Connected(demoDevice.name, demoDevice.macAddress)
            delay(WAIT_STEP_ON_MS)

            val offsets = floatArrayOf(-2.4f, 0.9f, -0.35f, 0.15f)
            for (offset in offsets) {
                val intermediate = roundToTenth((targetFinal + offset).coerceAtLeast(10f))
                emitReading(intermediate, isStabilized = false)
                delay(TICK_MS)
            }
            emitReading(targetFinal, isStabilized = true)
        }
    }

    fun disconnect() {
        weighJob?.cancel()
        weighJob = null
        _connectionState.value = ConnectionState.Disconnected
    }

    private fun emitReading(weightKg: Float, isStabilized: Boolean) {
        val measurement = ScaleMeasurement(
            weightKg = weightKg,
            isStabilized = isStabilized,
            deviceMac = demoDevice.macAddress,
            deviceName = demoDevice.name,
            source = MeasurementSource.SIMULATOR,
            timestampEpochMs = System.currentTimeMillis()
        )
        _connectionState.value = ConnectionState.Measuring(
            deviceName = demoDevice.name,
            macAddress = demoDevice.macAddress,
            measurement = measurement
        )
        _measurements.tryEmit(measurement)
    }

    private fun roundToTenth(value: Float): Float = (value * 10f).roundToInt() / 10f

    private companion object {
        const val DEFAULT_BASE_WEIGHT_KG = 75.4f
        const val CONNECT_STEP_MS = 450L
        const val WAIT_STEP_ON_MS = 350L
        const val TICK_MS = 420L
    }
}

/**
 * Единая точка управления подключением, объединяющая реальный BLE-менеджер и виртуальный симулятор.
 */
class CompositeScaleConnectionManager(
    private val bleManager: AndroidBleScaleManager,
    private val simulatedManager: SimulatedScaleManager = SimulatedScaleManager()
) : ScaleConnectionManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    override val discoveredDevices: StateFlow<List<DiscoveredScaleDevice>> = bleManager.discoveredDevices

    private val _measurements = MutableSharedFlow<ScaleMeasurement>(extraBufferCapacity = 32)
    override val measurements: SharedFlow<ScaleMeasurement> = _measurements.asSharedFlow()

    private var activeSimulated = false

    init {
        scope.launch {
            bleManager.connectionState.collect { state ->
                if (!activeSimulated) {
                    _connectionState.value = state
                }
            }
        }
        scope.launch {
            simulatedManager.connectionState.collect { state ->
                if (activeSimulated) {
                    _connectionState.value = state
                }
            }
        }
        scope.launch {
            bleManager.measurements.collect { _measurements.tryEmit(it) }
        }
        scope.launch {
            simulatedManager.measurements.collect { _measurements.tryEmit(it) }
        }
    }

    override fun isBluetoothSupported(): Boolean = bleManager.isBluetoothSupported()

    override fun isBluetoothEnabled(): Boolean = bleManager.isBluetoothEnabled()

    override fun startScan() {
        activeSimulated = false
        simulatedManager.disconnect()
        bleManager.startScan()
    }

    override fun stopScan() {
        bleManager.stopScan()
    }

    override fun connect(device: DiscoveredScaleDevice) {
        if (device.macAddress == BleConstants.DEMO_SCALE_MAC ||
            device.protocolType == ScaleProtocolType.SIMULATOR
        ) {
            startSimulatedWeighIn(null)
            return
        }
        activeSimulated = false
        simulatedManager.disconnect()
        bleManager.connect(device)
    }

    override fun disconnect() {
        activeSimulated = false
        simulatedManager.disconnect()
        bleManager.disconnect()
        _connectionState.value = ConnectionState.Disconnected
    }

    override fun startSimulatedWeighIn(referenceWeightKg: Float?) {
        bleManager.disconnect()
        activeSimulated = true
        simulatedManager.startWeighIn(referenceWeightKg)
    }

    override fun clearError() {
        bleManager.clearError()
        if (_connectionState.value is ConnectionState.Error) {
            _connectionState.value = ConnectionState.Disconnected
        }
    }
}
