@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package ru.icasi.weighttracker.data.repository

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.icasi.weighttracker.domain.model.DiscoveredScaleDevice
import ru.icasi.weighttracker.domain.model.MeasurementSource
import ru.icasi.weighttracker.domain.model.Pv26kTelemetry
import ru.icasi.weighttracker.domain.model.ScaleMeasurement
import ru.icasi.weighttracker.domain.model.ScaleProtocolType
import ru.icasi.weighttracker.testutil.FakeScaleConnectionManager
import ru.icasi.weighttracker.testutil.createTestRepository

class RepositoryAndAutoRecorderTest {

    @Test
    fun `auto recorder ignores unstable packets and deduplicates repeated stabilized packets`() = runTest {
        val repo = createTestRepository()
        repo.ensureDefaultProfile()
        val fakeBle = FakeScaleConnectionManager()
        val recorder = ScaleAutoRecorder(
            connectionManager = fakeBle,
            repository = repo,
            scope = backgroundScope
        )

        val unstable = ScaleMeasurement(
            weightKg = 74.1f,
            isStabilized = false,
            deviceMac = "AA:BB:CC:01",
            deviceName = "Scale",
            source = MeasurementSource.BLE,
            timestampEpochMs = 1_000L
        )
        assertFalse(recorder.handleMeasurement(unstable))
        assertEquals(0, repo.getAllRecordsOnce().size)

        val stable = unstable.copy(weightKg = 75.0f, isStabilized = true, timestampEpochMs = 2_000L)
        assertTrue(recorder.handleMeasurement(stable))
        assertEquals(1, repo.getAllRecordsOnce().size)

        // Повторный пакет через 2 секунды с тем же весом должен быть отфильтрован
        assertFalse(recorder.handleMeasurement(stable.copy(timestampEpochMs = 4_000L)))
        assertEquals(1, repo.getAllRecordsOnce().size)

        // Новое взвешивание спустя 20 секунд сохраняется
        assertTrue(recorder.handleMeasurement(stable.copy(weightKg = 74.8f, timestampEpochMs = 22_000L)))
        assertEquals(2, repo.getAllRecordsOnce().size)
    }

    @Test
    fun `auto recorder skips PV-26K overload or below 5kg and saves net weight with SPP protocol`() = runTest {
        val repo = createTestRepository()
        repo.ensureDefaultProfile()
        val fakeBle = FakeScaleConnectionManager()
        val sppDevice = DiscoveredScaleDevice(
            macAddress = "00:11:22:33:44:55",
            name = "ПВ-26К SPP",
            rssi = -55,
            protocolType = ScaleProtocolType.PV26K_SPP,
            isSupportedScale = true
        )
        fakeBle.pairedClassicDevices.value = listOf(sppDevice)
        val recorder = ScaleAutoRecorder(
            connectionManager = fakeBle,
            repository = repo,
            scope = backgroundScope
        )

        val overloadMeasurement = ScaleMeasurement(
            weightKg = 155.0f,
            isStabilized = false,
            deviceMac = sppDevice.macAddress,
            deviceName = sppDevice.name,
            source = MeasurementSource.BLE,
            timestampEpochMs = 1_000L,
            telemetry = Pv26kTelemetry(
                grossKg = 155.0f,
                tareKg = 0.0f,
                netKg = 155.0f,
                batteryPercent = 90,
                isOverload = true,
                isZero = false,
                isTareActive = false,
                isHoldActive = false
            )
        )
        assertFalse(recorder.handleMeasurement(overloadMeasurement))

        val tooLightMeasurement = overloadMeasurement.copy(
            weightKg = 2.4f,
            isStabilized = true,
            timestampEpochMs = 5_000L,
            telemetry = overloadMeasurement.telemetry!!.copy(grossKg = 2.4f, netKg = 2.4f, isOverload = false)
        )
        assertFalse(recorder.handleMeasurement(tooLightMeasurement))

        val validNetMeasurement = tooLightMeasurement.copy(
            weightKg = 74.2f,
            timestampEpochMs = 15_000L,
            telemetry = tooLightMeasurement.telemetry!!.copy(grossKg = 76.2f, tareKg = 2.0f, netKg = 74.2f, isTareActive = true)
        )
        assertTrue(recorder.handleMeasurement(validNetMeasurement))
        val savedRecords = repo.getAllRecordsOnce()
        assertEquals(1, savedRecords.size)
        assertEquals(74.2f, savedRecords.first().weightKg, 0.001f)
        val savedSppDevice = repo.observeDevices().first().firstOrNull { it.macAddress == sppDevice.macAddress }
        assertNotNull(savedSppDevice)
        assertEquals(ScaleProtocolType.PV26K_SPP, savedSppDevice!!.protocolType)

        val bleUartMac = "AA:BB:CC:11:22:33"
        val bleUartMeasurement = validNetMeasurement.copy(
            deviceMac = bleUartMac,
            deviceName = "ПВ-26К BLE",
            weightKg = 74.5f,
            timestampEpochMs = 30_000L
        )
        assertTrue(recorder.handleMeasurement(bleUartMeasurement))
        val savedBleDevice = repo.observeDevices().first().firstOrNull { it.macAddress == bleUartMac }
        assertNotNull(savedBleDevice)
        assertEquals(ScaleProtocolType.PV26K_BLE_UART, savedBleDevice!!.protocolType)
    }

    @Test
    fun `repository seeds demo dataset and calculates bmi`() = runTest(UnconfinedTestDispatcher()) {
        val repo = createTestRepository()
        repo.seedDemoDataset(nowMs = 1_700_000_000_000L)

        val records = repo.getAllRecordsOnce()
        assertEquals(30, records.size)
        assertNotNull(records.first().bmi)
    }
}
