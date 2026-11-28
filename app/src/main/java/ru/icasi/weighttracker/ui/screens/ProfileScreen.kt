package ru.icasi.weighttracker.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dataset
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.icasi.weighttracker.domain.model.WeightUnit
import ru.icasi.weighttracker.ui.viewmodel.ProfileViewModel
import java.util.Locale

@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var nameInput by remember { mutableStateOf(state.profile.name) }
    var heightInput by remember { mutableStateOf(state.profile.heightCm.toInt().toString()) }
    var targetInput by remember { mutableStateOf(formatTargetInput(state.profile.targetWeightKg, state.profile.unit)) }
    var showClearConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(state.profile) {
        nameInput = state.profile.name
        heightInput = state.profile.heightCm.toInt().toString()
        targetInput = formatTargetInput(state.profile.targetWeightKg, state.profile.unit)
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val exportedCount = withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.use { viewModel.exportCsvToStream(it) } ?: 0
            }
            onShowMessage("Экспортировано записей в CSV: $exportedCount")
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ProfileFormCard(
                nameInput = nameInput,
                heightInput = heightInput,
                targetInput = targetInput,
                selectedUnit = state.profile.unit,
                onNameChange = { nameInput = it },
                onHeightChange = { heightInput = it },
                onTargetChange = { targetInput = it.replace(',', '.') },
                onUnitSelect = viewModel::updateUnit,
                onSaveClick = {
                    val height = heightInput.toFloatOrNull() ?: state.profile.heightCm
                    val target = targetInput.toFloatOrNull() ?: state.profile.unit.fromKg(state.profile.targetWeightKg)
                    viewModel.saveProfileSettings(nameInput, height, target, state.profile.unit)
                    onShowMessage("Параметры профиля сохранены")
                }
            )
        }
        item {
            DataManagementCard(
                recordsCount = state.totalRecordsCount,
                onExportCsv = { exportCsvLauncher.launch("weight_history.csv") },
                onSeedData = {
                    viewModel.seedTestDataset()
                    onShowMessage("Загружен тестовый набор данных (30 дней)")
                },
                onClearClick = { showClearConfirm = true }
            )
        }
        item { AboutAppCard() }
    }

    if (showClearConfirm) {
        ClearHistoryConfirmDialog(
            recordsCount = state.totalRecordsCount,
            onDismiss = { showClearConfirm = false },
            onConfirm = {
                viewModel.clearAllHistory()
                showClearConfirm = false
                onShowMessage("История взвешиваний очищена")
            }
        )
    }
}

private fun formatTargetInput(targetWeightKg: Float, unit: WeightUnit): String =
    String.format(Locale.US, "%.1f", unit.fromKg(targetWeightKg))

@Composable
private fun ProfileFormCard(
    nameInput: String,
    heightInput: String,
    targetInput: String,
    selectedUnit: WeightUnit,
    onNameChange: (String) -> Unit,
    onHeightChange: (String) -> Unit,
    onTargetChange: (String) -> Unit,
    onUnitSelect: (WeightUnit) -> Unit,
    onSaveClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Профиль пользователя", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = nameInput,
                onValueChange = onNameChange,
                label = { Text("Имя") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = heightInput,
                    onValueChange = onHeightChange,
                    label = { Text("Рост (см)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = targetInput,
                    onValueChange = onTargetChange,
                    label = { Text("Цель (${selectedUnit.shortLabel})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (unit in WeightUnit.entries) {
                    FilterChip(
                        selected = selectedUnit == unit,
                        onClick = { onUnitSelect(unit) },
                        label = { Text("Единицы: ${unit.shortLabel}") }
                    )
                }
            }
            Button(onClick = onSaveClick, modifier = Modifier.fillMaxWidth()) {
                Text("Сохранить профиль")
            }
        }
    }
}

@Composable
private fun AboutAppCard() {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text("О приложении", style = MaterialTheme.typography.titleMedium)
            Text(
                "ВесыТрекер v1.0.0 · ПМ.03 «Ревьюирование программных модулей»",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                "Поддержка Bluetooth SIG GATT: Weight Scale Service (0x181D / 0x2A9D) " +
                    "и Body Composition (0x181B / 0x2A9C).",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ClearHistoryConfirmDialog(
    recordsCount: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Очистить историю?") },
        text = {
            Text("Будут удалены все записи взвешиваний ($recordsCount). Это действие нельзя отменить.")
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Удалить всё")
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
private fun DataManagementCard(
    recordsCount: Int,
    onExportCsv: () -> Unit,
    onSeedData: () -> Unit,
    onClearClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Данные и тестирование (записей: $recordsCount)", style = MaterialTheme.typography.titleMedium)
            Button(
                onClick = onExportCsv,
                enabled = recordsCount > 0,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.FileDownload, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Экспорт истории в CSV")
            }
            OutlinedButton(
                onClick = onSeedData,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Dataset, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Заполнить тестовые данные (30 дней)")
            }
            OutlinedButton(
                onClick = onClearClick,
                enabled = recordsCount > 0,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.DeleteForever, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Очистить историю")
            }
        }
    }
}
