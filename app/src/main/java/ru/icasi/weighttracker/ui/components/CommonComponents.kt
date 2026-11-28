package ru.icasi.weighttracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ru.icasi.weighttracker.domain.model.BmiCategory
import ru.icasi.weighttracker.domain.model.BmiResult
import ru.icasi.weighttracker.domain.model.WeightUnit
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val fullDatePattern = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
private val shortDatePattern = DateTimeFormatter.ofPattern("dd.MM")

fun formatWeight(weightKg: Float, unit: WeightUnit, withUnit: Boolean = true): String {
    val converted = unit.fromKg(weightKg)
    val numeric = String.format(Locale.getDefault(), "%.1f", converted)
    return if (withUnit) "$numeric ${unit.shortLabel}" else numeric
}

fun formatSignedDelta(deltaKg: Float, unit: WeightUnit): String {
    val converted = unit.fromKg(deltaKg)
    val sign = if (converted > 0f) "+" else ""
    return String.format(Locale.getDefault(), "%s%.1f %s", sign, converted, unit.shortLabel)
}

fun formatFullDateTime(epochMs: Long): String =
    fullDatePattern.withLocale(Locale.getDefault())
        .format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

fun formatShortDate(epochMs: Long): String =
    shortDatePattern.withLocale(Locale.getDefault())
        .format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

@Composable
fun BmiBadge(bmi: BmiResult, modifier: Modifier = Modifier) {
    val (bg, fg) = when (bmi.category) {
        BmiCategory.UNDERWEIGHT -> Color(0xFFD6E4FF) to Color(0xFF003258)
        BmiCategory.NORMAL -> Color(0xFFB0F2D3) to Color(0xFF003824)
        BmiCategory.OVERWEIGHT -> Color(0xFFFFE0B2) to Color(0xFF4A2800)
        BmiCategory.OBESE -> Color(0xFFFFDAD6) to Color(0xFF410002)
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Text(
            text = String.format(
                Locale.getDefault(),
                "ИМТ %.1f · %s",
                bmi.value,
                bmi.category.displayLabel
            ),
            color = fg,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ManualWeightDialog(
    unit: WeightUnit,
    initialWeightKg: Float?,
    onDismiss: () -> Unit,
    onConfirm: (Float, String) -> Unit
) {
    val initialText = initialWeightKg?.let {
        String.format(Locale.US, "%.1f", unit.fromKg(it))
    } ?: ""
    var weightText by remember { mutableStateOf(initialText) }
    var noteText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ввод взвешивания") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = weightText,
                    onValueChange = {
                        weightText = it.replace(',', '.')
                        errorText = null
                    },
                    label = { Text("Вес (${unit.shortLabel})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    isError = errorText != null,
                    supportingText = errorText?.let { msg -> { Text(msg) } },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Заметка (необязательно)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val parsed = weightText.toFloatOrNull()
                    val kg = parsed?.let { unit.toKg(it) }
                    if (kg == null || kg !in 5f..350f) {
                        errorText = "Введите корректное значение (от 5 до 350 кг)"
                    } else {
                        onConfirm(parsed, noteText)
                        onDismiss()
                    }
                }
            ) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}

@Composable
fun NoteEditDialog(
    initialNote: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialNote) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Заметка к замеру") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Комментарий") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(text)
                    onDismiss()
                }
            ) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}
