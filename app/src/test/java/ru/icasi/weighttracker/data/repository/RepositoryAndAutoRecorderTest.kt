package ru.icasi.weighttracker.data.repository

import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.icasi.weighttracker.domain.model.MeasurementSource
import ru.icasi.weighttracker.domain.model.ScaleMeasurement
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
    fun `repository seeds demo dataset and calculates bmi`() = runTest(UnconfinedTestDispatcher()) {
        val repo = createTestRepository()
        repo.seedDemoDataset(nowMs = 1_700_000_000_000L)

        val records = repo.getAllRecordsOnce()
        assertEquals(30, records.size)
        assertNotNull(records.first().bmi)
    }
}
