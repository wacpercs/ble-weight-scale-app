package ru.icasi.weighttracker.domain.usecase

import ru.icasi.weighttracker.domain.model.BmiCategory
import ru.icasi.weighttracker.domain.model.BmiResult

private const val CM_IN_METER = 100f
private const val BMI_UNDERWEIGHT_LIMIT = 18.5f
private const val BMI_NORMAL_LIMIT = 25.0f
private const val BMI_OVERWEIGHT_LIMIT = 30.0f

/**
 * Калькулятор индекса массы тела (ИМТ) по методике ВОЗ.
 */
object BmiCalculator {

    /**
     * Рассчитывает ИМТ и категорию массы тела по весу в килограммах и росту в сантиметрах.
     * Возвращает `null`, если входные значения не положительны.
     */
    fun calculate(weightKg: Float, heightCm: Float): BmiResult? {
        if (weightKg <= 0f || heightCm <= 0f) {
            return null
        }
        val heightMeters = heightCm / CM_IN_METER
        val bmiValue = weightKg / (heightMeters * heightMeters)
        val category = when {
            bmiValue < BMI_UNDERWEIGHT_LIMIT -> BmiCategory.UNDERWEIGHT
            bmiValue < BMI_NORMAL_LIMIT -> BmiCategory.NORMAL
            bmiValue < BMI_OVERWEIGHT_LIMIT -> BmiCategory.OVERWEIGHT
            else -> BmiCategory.OBESE
        }
        return BmiResult(value = bmiValue, category = category)
    }
}
