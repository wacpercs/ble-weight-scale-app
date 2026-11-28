package ru.icasi.weighttracker.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import ru.icasi.weighttracker.domain.model.BmiCategory
import ru.icasi.weighttracker.domain.model.MeasurementSource
import ru.icasi.weighttracker.domain.model.WeightRecord

class DomainCalculatorsTest {

    @Test
    fun `bmi calculator returns expected values and categories`() {
        val normal = BmiCalculator.calculate(weightKg = 75f, heightCm = 178f)
        assertNotNull(normal)
        assertEquals(23.67f, normal!!.value, 0.05f)
        assertEquals(BmiCategory.NORMAL, normal.category)

        assertEquals(BmiCategory.UNDERWEIGHT, BmiCalculator.calculate(50f, 180f)!!.category)
        assertEquals(BmiCategory.OVERWEIGHT, BmiCalculator.calculate(85f, 175f)!!.category)
        assertEquals(BmiCategory.OBESE, BmiCalculator.calculate(105f, 175f)!!.category)
    }

    @Test
    fun `bmi calculator protects against zero or negative inputs`() {
        assertNull(BmiCalculator.calculate(weightKg = 75f, heightCm = 0f))
        assertNull(BmiCalculator.calculate(weightKg = 0f, heightCm = 175f))
        assertNull(BmiCalculator.calculate(weightKg = -60f, heightCm = 175f))
    }

    @Test
    fun `statistics calculator handles empty and unsorted records`() {
        val empty = WeightStatisticsCalculator.calculate(emptyList(), targetWeightKg = 70f)
        assertEquals(0, empty.recordCount)
        assertNull(empty.latestWeightKg)

        // Передаём записи в произвольном порядке времени
        val records = listOf(
            WeightRecord(id = 2, weightKg = 76.0f, bmi = null, timestampEpochMs = 2_000L, source = MeasurementSource.BLE),
            WeightRecord(id = 1, weightKg = 78.0f, bmi = null, timestampEpochMs = 1_000L, source = MeasurementSource.BLE),
            WeightRecord(id = 3, weightKg = 75.0f, bmi = null, timestampEpochMs = 3_000L, source = MeasurementSource.BLE)
        )
        val stats = WeightStatisticsCalculator.calculate(records, targetWeightKg = 72.0f)

        assertEquals(3, stats.recordCount)
        assertEquals(75.0f, stats.latestWeightKg!!, 0.01f)
        assertEquals(76.0f, stats.previousWeightKg!!, 0.01f)
        assertEquals(-1.0f, stats.deltaFromPreviousKg!!, 0.01f)
        assertEquals(-3.0f, stats.deltaOverPeriodKg!!, 0.01f)
        assertEquals(75.0f, stats.minWeightKg!!, 0.01f)
        assertEquals(78.0f, stats.maxWeightKg!!, 0.01f)
        assertEquals(76.33f, stats.averageWeightKg!!, 0.05f)
        assertEquals(3.0f, stats.remainingToTargetKg!!, 0.01f)
    }
}
