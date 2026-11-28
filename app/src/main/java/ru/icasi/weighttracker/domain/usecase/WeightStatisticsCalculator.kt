package ru.icasi.weighttracker.domain.usecase

import ru.icasi.weighttracker.domain.model.WeightRecord
import ru.icasi.weighttracker.domain.model.WeightStatistics

/**
 * Калькулятор сводной статистики динамики веса по списку замеров.
 */
object WeightStatisticsCalculator {

    /**
     * Вычисляет статистику за период. Список записей может быть передан в любом порядке.
     */
    fun calculate(records: List<WeightRecord>, targetWeightKg: Float?): WeightStatistics {
        if (records.isEmpty()) {
            return WeightStatistics()
        }
        val ascending = records.sortedBy { it.timestampEpochMs }
        val first = ascending.first()
        val latest = ascending.last()
        val previous = if (ascending.size >= 2) ascending[ascending.size - 2] else null

        var minWeight = Float.MAX_VALUE
        var maxWeight = Float.MIN_VALUE
        var sum = 0.0
        for (record in ascending) {
            if (record.weightKg < minWeight) minWeight = record.weightKg
            if (record.weightKg > maxWeight) maxWeight = record.weightKg
            sum += record.weightKg.toDouble()
        }

        val average = (sum / ascending.size).toFloat()
        val deltaFromPrevious = previous?.let { latest.weightKg - it.weightKg }
        val deltaOverPeriod = if (ascending.size >= 2) latest.weightKg - first.weightKg else 0f
        val remainingToTarget = targetWeightKg
            ?.takeIf { it > 0f }
            ?.let { latest.weightKg - it }

        return WeightStatistics(
            latestWeightKg = latest.weightKg,
            previousWeightKg = previous?.weightKg,
            deltaFromPreviousKg = deltaFromPrevious,
            minWeightKg = minWeight,
            maxWeightKg = maxWeight,
            averageWeightKg = average,
            deltaOverPeriodKg = deltaOverPeriod,
            remainingToTargetKg = remainingToTarget,
            recordCount = ascending.size
        )
    }
}
