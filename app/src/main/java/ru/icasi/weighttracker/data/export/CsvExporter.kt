package ru.icasi.weighttracker.data.export

import ru.icasi.weighttracker.domain.model.WeightRecord
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Экспорт истории взвешиваний в формат CSV (UTF-8 с BOM для корректного открытия в Excel).
 */
class CsvExporter(
    private val zoneId: ZoneId = ZoneId.systemDefault()
) {
    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)

    /**
     * Формирует текстовое содержимое CSV-файла по списку записей.
     */
    fun buildCsvContent(records: List<WeightRecord>): String {
        val builder = StringBuilder()
        builder.append('\uFEFF')
        builder.append("id,timestamp,weight_kg,bmi,source,is_stabilized,device_mac,note\n")
        val sorted = records.sortedByDescending { it.timestampEpochMs }
        for (record in sorted) {
            val formattedTime = dateFormatter.format(
                Instant.ofEpochMilli(record.timestampEpochMs).atZone(zoneId)
            )
            val bmiStr = record.bmi?.let { String.format(Locale.US, "%.2f", it) } ?: ""
            val weightStr = String.format(Locale.US, "%.2f", record.weightKg)
            builder
                .append(record.id).append(',')
                .append(escapeCsv(formattedTime)).append(',')
                .append(weightStr).append(',')
                .append(bmiStr).append(',')
                .append(escapeCsv(record.source.name)).append(',')
                .append(record.isStabilized).append(',')
                .append(escapeCsv(record.deviceMac.orEmpty())).append(',')
                .append(escapeCsv(record.note))
                .append('\n')
        }
        return builder.toString()
    }

    /**
     * Записывает CSV-отчёт в переданный поток вывода.
     */
    fun writeToStream(records: List<WeightRecord>, outputStream: OutputStream) {
        val content = buildCsvContent(records)
        outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write(content)
        }
    }

    private fun escapeCsv(raw: String): String {
        val needsQuotes = raw.contains(',') || raw.contains('"') || raw.contains('\n') || raw.contains('\r')
        if (!needsQuotes) {
            return raw
        }
        return "\"${raw.replace("\"", "\"\"")}\""
    }
}
