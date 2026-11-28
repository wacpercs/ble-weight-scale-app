package ru.icasi.weighttracker.data.ble

import ru.icasi.weighttracker.domain.model.MeasurementSource
import ru.icasi.weighttracker.domain.model.Pv26kTelemetry
import ru.icasi.weighttracker.domain.model.ScaleCommand
import ru.icasi.weighttracker.domain.model.ScaleMeasurement
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Кодек текстового протокола весового терминала ПВ-26К:
 * `G=+000.00,T=+000.00,N=+000.00,B=+000100,o,z,t,h,s;$0D$0A`
 */
object Pv26kProtocolCodec {

    private const val EXPECTED_TOKENS = 9
    private const val DATA_FIELD_LENGTH = 7
    private const val MAX_BATTERY_PERCENT = 100
    private const val MIN_BATTERY_PERCENT = 0

    /**
     * Разбирает одну завершённую строку протокола ПВ-26К.
     * Возвращает `null`, если строка не соответствует формату протокола.
     */
    fun parseFrame(
        rawFrame: String,
        deviceMac: String,
        deviceName: String,
        source: MeasurementSource
    ): ScaleMeasurement? {
        val cleaned = rawFrame.trim().removeSuffix(";").trim()
        val parts = cleaned.split(',')
        if (parts.size != EXPECTED_TOKENS) return null

        val parsed = parseTokens(parts) ?: return null
        return ScaleMeasurement(
            weightKg = parsed.telemetry.netKg,
            isStabilized = parsed.isStable && !parsed.telemetry.isOverload,
            deviceMac = deviceMac,
            deviceName = deviceName,
            source = source,
            telemetry = parsed.telemetry
        )
    }

    private fun parseTokens(parts: List<String>): ParsedFrameTokens? {
        val numbers = listOf(
            parseLabeledField(parts[0], "G="),
            parseLabeledField(parts[1], "T="),
            parseLabeledField(parts[2], "N="),
            parseLabeledField(parts[3], "B=")
        )
        val flags = listOf(
            parseFlag(parts[4], 'O'),
            parseFlag(parts[5], 'Z'),
            parseFlag(parts[6], 'T'),
            parseFlag(parts[7], 'H'),
            parseFlag(parts[8], 'S')
        )
        if (numbers.any { it == null } || flags.any { it == null }) return null

        val nums = numbers.filterNotNull()
        val flgs = flags.filterNotNull()
        val batteryPercent = nums[3].roundToInt().coerceIn(MIN_BATTERY_PERCENT, MAX_BATTERY_PERCENT)
        val telemetry = Pv26kTelemetry(
            grossKg = nums[0],
            tareKg = nums[1],
            netKg = nums[2],
            batteryPercent = batteryPercent,
            isOverload = flgs[0],
            isZero = flgs[1],
            isTareActive = flgs[2],
            isHoldActive = flgs[3]
        )
        return ParsedFrameTokens(telemetry = telemetry, isStable = flgs[4])
    }

    private data class ParsedFrameTokens(
        val telemetry: Pv26kTelemetry,
        val isStable: Boolean
    )

    /**
     * Разбирает 7-байтовое поле данных (`+000.00` или `+000100`).
     * Если точка отсутствует, символ после знака обязан быть `'0'`.
     */
    internal fun parseDataField(raw: String): Float? {
        if (raw.length != DATA_FIELD_LENGTH) return null
        val sign = raw[0]
        if (sign != '+' && sign != '-') return null
        val body = raw.substring(1)
        val isValidPattern = if ('.' in body) {
            body.count { it == '.' } == 1 && body.all { it.isDigit() || it == '.' }
        } else {
            body.startsWith('0') && body.all { it.isDigit() }
        }
        return if (isValidPattern) raw.toFloatOrNull() else null
    }

    /**
     * Формирует строку кадра ПВ-26К для симулятора и тестов.
     */
    fun formatFrame(
        grossKg: Float,
        tareKg: Float,
        netKg: Float,
        batteryPercent: Int,
        isOverload: Boolean,
        isZero: Boolean,
        isTare: Boolean,
        isHold: Boolean,
        isStable: Boolean
    ): String {
        val gField = formatDecimalField(grossKg)
        val tField = formatDecimalField(tareKg)
        val nField = formatDecimalField(netKg)
        val bField = formatIntegerField(batteryPercent.coerceIn(0, 99999))
        val fO = if (isOverload) "o" else "_"
        val fZ = if (isZero) "z" else "_"
        val fT = if (isTare) "t" else "_"
        val fH = if (isHold) "h" else "_"
        val fS = if (isStable) "s" else "_"
        return "G=$gField,T=$tField,N=$nField,B=$bField,$fO,$fZ,$fT,$fH,$fS;\r\n"
    }

    /**
     * Кодирует терминальную команду ПВ-26К в ASCII-байты для отправки на весы.
     */
    fun encodeCommand(command: ScaleCommand, appendCrLf: Boolean = false): ByteArray {
        val text = if (appendCrLf) "${command.wireCommand}\r\n" else command.wireCommand
        return text.toByteArray(Charsets.US_ASCII)
    }

    private fun parseLabeledField(token: String, prefix: String): Float? {
        if (!token.startsWith(prefix, ignoreCase = true)) return null
        return parseDataField(token.substring(prefix.length))
    }

    private fun parseFlag(token: String, expectedChar: Char): Boolean? = when {
        token == "_" -> false
        token.length == 1 && token[0].equals(expectedChar, ignoreCase = true) -> true
        else -> null
    }

    private fun formatDecimalField(value: Float): String {
        val sign = if (value < 0f) '-' else '+'
        val clamped = abs(value).coerceAtMost(999.99f)
        return String.format(Locale.US, "%c%06.2f", sign, clamped)
    }

    private fun formatIntegerField(value: Int): String {
        val sign = if (value < 0) '-' else '+'
        return String.format(Locale.US, "%c%06d", sign, abs(value).coerceAtMost(99999))
    }
}

/**
 * Потоковый накопитель фрагментированных байтов протокола ПВ-26К.
 * Выделяет завершённые кадры, ограниченные символами `;` или `\n`.
 */
class Pv26kFrameBuffer {
    private val buffer = StringBuilder()

    /**
     * Добавляет очередную порцию байтов и возвращает список завершённых строк-кадров.
     */
    @Synchronized
    fun append(bytes: ByteArray): List<String> {
        if (bytes.isEmpty()) return emptyList()
        buffer.append(bytes.toString(Charsets.US_ASCII))
        if (buffer.length > MAX_BUFFER_CHARS) {
            buffer.delete(0, buffer.length - MAX_BUFFER_CHARS)
        }
        val frames = mutableListOf<String>()
        while (true) {
            val endIdx = findDelimiterIndex()
            if (endIdx < 0) break
            val frame = buffer.substring(0, endIdx).trim('\r', '\n', ' ')
            val removeTo = advancePastTerminator(endIdx)
            buffer.delete(0, removeTo)
            if (frame.isNotEmpty()) {
                frames.add(frame)
            }
        }
        return frames
    }

    @Synchronized
    fun clear() {
        buffer.clear()
    }

    private fun findDelimiterIndex(): Int {
        for (i in 0 until buffer.length) {
            val ch = buffer[i]
            if (ch == ';' || ch == '\n') {
                return i
            }
        }
        return -1
    }

    private fun advancePastTerminator(delimIdx: Int): Int {
        var idx = delimIdx + 1
        while (idx < buffer.length && (buffer[idx] == '\r' || buffer[idx] == '\n')) {
            idx++
        }
        return idx
    }

    private companion object {
        const val MAX_BUFFER_CHARS = 2048
    }
}
