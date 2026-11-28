package ru.icasi.weighttracker.domain.model

private const val POUNDS_PER_KG = 2.2046226f
private const val MILLIS_PER_DAY = 86_400_000L

/**
 * Единица отображения массы тела в интерфейсе и расчётах.
 */
enum class WeightUnit(val shortLabel: String) {
    KG("кг"),
    LB("lb");

    /**
     * Переводит массу из килограммов в выбранную единицу отображения.
     */
    fun fromKg(weightKg: Float): Float = when (this) {
        KG -> weightKg
        LB -> weightKg * POUNDS_PER_KG
    }

    /**
     * Переводит введённую пользователем массу в базовую единицу хранения — килограммы.
     */
    fun toKg(value: Float): Float = when (this) {
        KG -> value
        LB -> value / POUNDS_PER_KG
    }

    companion object {
        fun fromStored(value: String): WeightUnit =
            entries.firstOrNull { it.name == value } ?: KG
    }
}

/**
 * Источник происхождения записи взвешивания.
 */
enum class MeasurementSource(val displayLabel: String) {
    BLE("BLE-весы"),
    SIMULATOR("Симулятор"),
    MANUAL("Вручную");

    companion object {
        fun fromStored(value: String): MeasurementSource =
            entries.firstOrNull { it.name == value } ?: MANUAL
    }
}

/**
 * Категория индекса массы тела (ИМТ) по классификации ВОЗ.
 */
enum class BmiCategory(val displayLabel: String) {
    UNDERWEIGHT("Дефицит массы"),
    NORMAL("Норма"),
    OVERWEIGHT("Избыточный вес"),
    OBESE("Ожирение")
}

/**
 * Результат расчёта ИМТ.
 */
data class BmiResult(
    val value: Float,
    val category: BmiCategory
)

/**
 * Профиль пользователя приложения.
 */
data class UserProfile(
    val id: Int = 1,
    val name: String = "Никитин Н.Д.",
    val heightCm: Float = 178f,
    val targetWeightKg: Float = 74f,
    val unit: WeightUnit = WeightUnit.KG,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

/**
 * Запись единичного взвешивания.
 */
data class WeightRecord(
    val id: Long = 0L,
    val deviceMac: String? = null,
    val weightKg: Float,
    val bmi: Float?,
    val timestampEpochMs: Long,
    val source: MeasurementSource,
    val isStabilized: Boolean = true,
    val note: String = ""
)

/**
 * Временной диапазон фильтрации графика и статистики.
 */
enum class TimePeriod(val label: String, val days: Int?) {
    WEEK_7("7 дней", 7),
    MONTH_30("30 дней", 30),
    QUARTER_90("90 дней", 90),
    ALL("Всё время", null);

    /**
     * Возвращает нижнюю границу времени в миллисекундах UNIX для фильтрации записей.
     */
    fun cutoffEpochMs(nowMs: Long): Long? = days?.let { nowMs - it.toLong() * MILLIS_PER_DAY }
}

/**
 * Сводная статистика изменения массы тела за выбранный период.
 */
data class WeightStatistics(
    val latestWeightKg: Float? = null,
    val previousWeightKg: Float? = null,
    val deltaFromPreviousKg: Float? = null,
    val minWeightKg: Float? = null,
    val maxWeightKg: Float? = null,
    val averageWeightKg: Float? = null,
    val deltaOverPeriodKg: Float? = null,
    val remainingToTargetKg: Float? = null,
    val recordCount: Int = 0
)
