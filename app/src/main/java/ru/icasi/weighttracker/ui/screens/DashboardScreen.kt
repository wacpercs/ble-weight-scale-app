package ru.icasi.weighttracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.icasi.weighttracker.domain.model.ConnectionState
import ru.icasi.weighttracker.ui.components.BmiBadge
import ru.icasi.weighttracker.ui.components.ManualWeightDialog
import ru.icasi.weighttracker.ui.components.WeightChart
import ru.icasi.weighttracker.ui.components.formatFullDateTime
import ru.icasi.weighttracker.ui.components.formatSignedDelta
import ru.icasi.weighttracker.ui.components.formatWeight
import ru.icasi.weighttracker.ui.viewmodel.DashboardUiState
import ru.icasi.weighttracker.ui.viewmodel.DashboardViewModel

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onNavigateToDevices: () -> Unit,
    onNavigateToHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showManualDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            CurrentWeightCard(
                state = state,
                onOpenManualDialog = { showManualDialog = true }
            )
        }
        item {
            ActiveScaleCard(
                connectionState = state.connectionState,
                unit = state.profile.unit,
                onStartDemo = viewModel::startSimulatedWeighIn,
                onNavigateToDevices = onNavigateToDevices,
                onDisconnect = viewModel::disconnectScale,
                onClearError = viewModel::clearConnectionError
            )
        }
        item {
            TrendPreviewCard(
                state = state,
                onNavigateToHistory = onNavigateToHistory
            )
        }
    }

    if (showManualDialog) {
        ManualWeightDialog(
            unit = state.profile.unit,
            initialWeightKg = state.latestRecord?.weightKg ?: state.profile.targetWeightKg,
            onDismiss = { showManualDialog = false },
            onConfirm = { weightInUnit, note ->
                viewModel.addManualWeight(weightInUnit, note)
            }
        )
    }
}

@Composable
private fun CurrentWeightCard(
    state: DashboardUiState,
    onOpenManualDialog: () -> Unit
) {
    val latest = state.latestRecord
    val unit = state.profile.unit
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Текущий вес",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(onClick = onOpenManualDialog) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Вручную")
                }
            }
            Spacer(Modifier.height(8.dp))
            if (latest != null) {
                Text(
                    text = formatWeight(latest.weightKg, unit),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    state.latestBmi?.let { BmiBadge(bmi = it) }
                    state.statistics.deltaFromPreviousKg?.let { delta ->
                        Text(
                            text = "${formatSignedDelta(delta, unit)} к пред.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Замер: ${formatFullDateTime(latest.timestampEpochMs)} · ${latest.source.displayLabel}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                state.statistics.remainingToTargetKg?.let { remaining ->
                    Spacer(Modifier.height(6.dp))
                    val targetFormatted = formatWeight(state.profile.targetWeightKg, unit)
                    val diffText = formatSignedDelta(remaining, unit)
                    Text(
                        text = "Цель: $targetFormatted (отклонение: $diffText)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            } else {
                Text(
                    text = "— ${unit.shortLabel}",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Подключите напольные весы или добавьте первое взвешивание.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ActiveScaleCard(
    connectionState: ConnectionState,
    unit: ru.icasi.weighttracker.domain.model.WeightUnit,
    onStartDemo: () -> Unit,
    onNavigateToDevices: () -> Unit,
    onDisconnect: () -> Unit,
    onClearError: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.MonitorWeight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Bluetooth-весы",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            when (connectionState) {
                ConnectionState.Disconnected -> DisconnectedScaleContent(
                    onStartDemo = onStartDemo,
                    onNavigateToDevices = onNavigateToDevices
                )

                ConnectionState.Scanning -> {
                    Text("Поиск ближайших BLE-весов...", style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                is ConnectionState.Connecting -> {
                    Text("Подключение к ${connectionState.deviceName}...", style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                is ConnectionState.Connected -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.BluetoothConnected,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Подключено: ${connectionState.deviceName}. Встаньте на весы.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    OutlinedButton(onClick = onDisconnect) {
                        Text("Отключиться")
                    }
                }

                is ConnectionState.Measuring -> MeasuringScaleContent(
                    connectionState = connectionState,
                    unit = unit,
                    onStartDemo = onStartDemo,
                    onDisconnect = onDisconnect
                )

                is ConnectionState.Error -> {
                    Text(
                        text = connectionState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onNavigateToDevices) {
                            Text("К устройствам")
                        }
                        TextButton(onClick = onClearError) {
                            Text("Сбросить")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DisconnectedScaleContent(
    onStartDemo: () -> Unit,
    onNavigateToDevices: () -> Unit
) {
    Text(
        text = "Весы не подключены. Выберите физические BLE-весы или запустите симулятор взвешивания.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onStartDemo) {
            Icon(Icons.Default.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Демо-весы")
        }
        OutlinedButton(onClick = onNavigateToDevices) {
            Icon(Icons.AutoMirrored.Filled.BluetoothSearching, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Найти BLE")
        }
    }
}

@Composable
private fun MeasuringScaleContent(
    connectionState: ConnectionState.Measuring,
    unit: ru.icasi.weighttracker.domain.model.WeightUnit,
    onStartDemo: () -> Unit,
    onDisconnect: () -> Unit
) {
    val reading = connectionState.measurement
    Text(
        text = formatWeight(reading.weightKg, unit),
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.primary
    )
    Text(
        text = if (reading.isStabilized) {
            "Вес зафиксирован и сохранён в журнал (${connectionState.deviceName})"
        } else {
            "Стабилизация показаний (${connectionState.deviceName})..."
        },
        style = MaterialTheme.typography.bodyMedium,
        color = if (reading.isStabilized) {
            MaterialTheme.colorScheme.tertiary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    )
    if (!reading.isStabilized) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onStartDemo) {
                Text("Взвеситься ещё раз")
            }
            OutlinedButton(onClick = onDisconnect) {
                Text("Отключить")
            }
        }
    }
}

@Composable
private fun TrendPreviewCard(
    state: DashboardUiState,
    onNavigateToHistory: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Динамика последних замеров", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onNavigateToHistory) {
                    Text("Подробнее")
                }
            }
            WeightChart(
                recordsAsc = state.recentRecords,
                unit = state.profile.unit,
                targetWeightKg = state.profile.targetWeightKg,
                chartHeight = 140.dp,
                compactMode = true
            )
        }
    }
}
