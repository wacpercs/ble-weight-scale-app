package ru.icasi.weighttracker.testutil

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import ru.icasi.weighttracker.data.ble.ScaleConnectionManager
import ru.icasi.weighttracker.data.local.ScaleDeviceDao
import ru.icasi.weighttracker.data.local.ScaleDeviceEntity
import ru.icasi.weighttracker.data.local.UserProfileDao
import ru.icasi.weighttracker.data.local.UserProfileEntity
import ru.icasi.weighttracker.data.local.WeightRecordDao
import ru.icasi.weighttracker.data.local.WeightRecordEntity
import ru.icasi.weighttracker.data.repository.WeightRepository
import ru.icasi.weighttracker.domain.model.ConnectionState
import ru.icasi.weighttracker.domain.model.DiscoveredScaleDevice
import ru.icasi.weighttracker.domain.model.ScaleCommand
import ru.icasi.weighttracker.domain.model.ScaleMeasurement

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val dispatcher: TestDispatcher = UnconfinedTestDispatcher()
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}

class FakeUserProfileDao : UserProfileDao {
    private val state = MutableStateFlow<UserProfileEntity?>(null)

    override fun observeProfile(): Flow<UserProfileEntity?> = state

    override suspend fun getProfileOnce(): UserProfileEntity? = state.value

    override suspend fun upsert(profile: UserProfileEntity) {
        state.value = profile
    }
}

class FakeScaleDeviceDao : ScaleDeviceDao {
    private val map = linkedMapOf<String, ScaleDeviceEntity>()
    private val state = MutableStateFlow<List<ScaleDeviceEntity>>(emptyList())

    override fun observeDevices(): Flow<List<ScaleDeviceEntity>> = state

    override suspend fun upsert(device: ScaleDeviceEntity) {
        map[device.macAddress] = device
        emitSorted()
    }

    override suspend fun upsertAll(devices: List<ScaleDeviceEntity>) {
        devices.forEach { map[it.macAddress] = it }
        emitSorted()
    }

    private fun emitSorted() {
        state.value = map.values.sortedByDescending { it.lastConnectedAtEpochMs }
    }
}

class FakeWeightRecordDao : WeightRecordDao {
    private var nextId = 1L
    private val state = MutableStateFlow<List<WeightRecordEntity>>(emptyList())

    override fun observeAllDesc(): Flow<List<WeightRecordEntity>> =
        state.map { list -> list.sortedByDescending { it.timestampEpochMs } }

    override suspend fun getAllDescOnce(): List<WeightRecordEntity> =
        state.value.sortedByDescending { it.timestampEpochMs }

    override suspend fun insert(record: WeightRecordEntity): Long {
        val assignedId = if (record.id == 0L) nextId++ else record.id
        val stored = record.copy(id = assignedId)
        state.value = state.value.filterNot { it.id == assignedId } + stored
        return assignedId
    }

    override suspend fun insertAll(records: List<WeightRecordEntity>) {
        records.forEach { insert(it) }
    }

    override suspend fun updateNote(recordId: Long, note: String) {
        state.value = state.value.map { if (it.id == recordId) it.copy(note = note) else it }
    }

    override suspend fun deleteById(recordId: Long) {
        state.value = state.value.filterNot { it.id == recordId }
    }

    override suspend fun deleteAll() {
        state.value = emptyList()
    }
}

class FakeScaleConnectionManager : ScaleConnectionManager {
    override val connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val discoveredDevices = MutableStateFlow<List<DiscoveredScaleDevice>>(emptyList())
    override val pairedClassicDevices = MutableStateFlow<List<DiscoveredScaleDevice>>(emptyList())
    private val _measurements = MutableSharedFlow<ScaleMeasurement>(extraBufferCapacity = 8)
    override val measurements: SharedFlow<ScaleMeasurement> = _measurements
    override val autoPollEnabled = MutableStateFlow(false)
    override val appendCrLfToCommands = MutableStateFlow(false)

    var simulatedWeighInCalls = 0
    var scanStartedCalls = 0
    var refreshPairedCalls = 0
    val sentCommands = mutableListOf<ScaleCommand>()

    override fun isBluetoothSupported(): Boolean = true
    override fun isBluetoothEnabled(): Boolean = true
    override fun refreshPairedDevices() {
        refreshPairedCalls++
    }

    override fun startScan() {
        scanStartedCalls++
        connectionState.value = ConnectionState.Scanning
    }

    override fun stopScan() {
        connectionState.value = ConnectionState.Disconnected
    }

    override fun connect(device: DiscoveredScaleDevice) {
        connectionState.value = ConnectionState.Connected(device.name, device.macAddress)
    }

    override fun disconnect() {
        connectionState.value = ConnectionState.Disconnected
    }

    override fun startSimulatedWeighIn(referenceWeightKg: Float?) {
        simulatedWeighInCalls++
    }

    override fun sendCommand(command: ScaleCommand) {
        sentCommands.add(command)
    }

    override fun updateCommandSettings(autoPoll: Boolean, appendCrLf: Boolean) {
        autoPollEnabled.value = autoPoll
        appendCrLfToCommands.value = appendCrLf
    }

    override fun clearError() {
        connectionState.value = ConnectionState.Disconnected
    }

    suspend fun emitMeasurement(measurement: ScaleMeasurement) {
        _measurements.emit(measurement)
    }
}

fun createTestRepository(): WeightRepository = WeightRepository(
    userProfileDao = FakeUserProfileDao(),
    scaleDeviceDao = FakeScaleDeviceDao(),
    weightRecordDao = FakeWeightRecordDao()
)
