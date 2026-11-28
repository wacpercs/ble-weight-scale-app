package ru.icasi.weighttracker.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.icasi.weighttracker.domain.model.ConnectionState
import ru.icasi.weighttracker.domain.model.Pv26kTelemetry
import ru.icasi.weighttracker.domain.model.ScaleCommand
import ru.icasi.weighttracker.domain.model.WeightUnit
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
                state = state,
                onStartDemo = viewModel::startSimulatedWeighIn,
                onNavigateToDevices = onNavigateToDevices,
                onDisconnect = viewModel::disconnectScale,
                onClearError = viewModel::clearConnectionError,
                onSendCommand = viewModel::sendScaleCommand,
                onToggleAutoPoll = viewModel::setAutoPollEnabled,
                onToggleCrLf = viewModel::setAppendCrLfToCommands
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
            onConfirm = { weightInUnit, note -> viewModel.addManualWeight(weightInUnit, note) }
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
                LatestWeightDetails(
                    weightKg = latest.weightKg,
                    timestampMs = latest.timestampEpochMs,
                    sourceLabel = latest.source.displayLabel,
                    state = state
                )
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
private fun LatestWeightDetails(
    weightKg: Float,
    timestampMs: Long,
    sourceLabel: String,
    state: DashboardUiState
) {
    val unit = state.profile.unit
    Text(
        text = formatWeight(weightKg, unit),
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
        text = "Замер: ${formatFullDateTime(timestampMs)} · $sourceLabel",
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
}

@Composable
private fun ActiveScaleCard(
    state: DashboardUiState,
    onStartDemo: () -> Unit,
    onNavigateToDevices: () -> Unit,
    onDisconnect: () -> Unit,
    onClearError: () -> Unit,
    onSendCommand: (ScaleCommand) -> Unit,
    onToggleAutoPoll: (Boolean) -> Unit,
    onToggleCrLf: (Boolean) -> Unit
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
                Icon(Icons.Default.MonitorWeight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Bluetooth-весы / Терминал ПВ-26К", style = MaterialTheme.typography.titleMedium)
            }

            when (val connection = state.connectionState) {
                ConnectionState.Disconnected -> DisconnectedScaleContent(
                    onStartDemo = onStartDemo,
                    onNavigateToDevices = onNavigateToDevices
                )

                ConnectionState.Scanning -> {
                    Text("Поиск ближайших Bluetooth-весов...", style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                is ConnectionState.Connecting -> {
                    Text("Подключение к ${connection.deviceName}...", style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                is ConnectionState.Connected -> ConnectedScaleContent(
                    connection = connection,
                    state = state,
                    onDisconnect = onDisconnect,
                    onSendCommand = onSendCommand,
                    onToggleAutoPoll = onToggleAutoPoll,
                    onToggleCrLf = onToggleCrLf
                )

                is ConnectionState.Measuring -> MeasuringScaleContent(
                    connectionState = connection,
                    state = state,
                    onStartDemo = onStartDemo,
                    onDisconnect = onDisconnect,
                    onSendCommand = onSendCommand,
                    onToggleAutoPoll = onToggleAutoPoll,
                    onToggleCrLf = onToggleCrLf
                )

                is ConnectionState.Error -> {
                    Text(connection.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onNavigateToDevices) { Text("К устройствам") }
                        TextButton(onClick = onClearError) { Text("Сбросить") }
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
        text = "Весы не подключены. Выберите устройство (BLE / ПВ-26К SPP) или запустите демо-симулятор.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onStartDemo) {
            Icon(Icons.Default.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Демо ПВ-26К")
        }
        OutlinedButton(onClick = onNavigateToDevices) {
            Icon(Icons.AutoMirrored.Filled.BluetoothSearching, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Выбрать весы")
        }
    }
}

@Composable
private fun ConnectedScaleContent(
    connection: ConnectionState.Connected,
    state: DashboardUiState,
    onDisconnect: () -> Unit,
    onSendCommand: (ScaleCommand) -> Unit,
    onToggleAutoPoll: (Boolean) -> Unit,
    onToggleCrLf: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.BluetoothConnected, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text("Подключено: ${connection.deviceName}. Ожидание данных...", style = MaterialTheme.typography.bodyMedium)
    }
    if (connection.supportsCommands) {
        Pv26kCommandPanel(
            autoPollEnabled = state.autoPollEnabled,
            appendCrLf = state.appendCrLfToCommands,
            onSendCommand = onSendCommand,
            onToggleAutoPoll = onToggleAutoPoll,
            onToggleCrLf = onToggleCrLf
        )
    }
    OutlinedButton(onClick = onDisconnect) { Text("Отключиться") }
}

@Composable
private fun MeasuringScaleContent(
    connectionState: ConnectionState.Measuring,
    state: DashboardUiState,
    onStartDemo: () -> Unit,
    onDisconnect: () -> Unit,
    onSendCommand: (ScaleCommand) -> Unit,
    onToggleAutoPoll: (Boolean) -> Unit,
    onToggleCrLf: (Boolean) -> Unit
) {
    val reading = connectionState.measurement
    val unit = state.profile.unit
    val isOverload = reading.telemetry?.isOverload == true

    Text(
        text = if (isOverload) "ПЕРЕГРУЗКА (НПВ)" else formatWeight(reading.weightKg, unit),
        style = MaterialTheme.typography.displaySmall,
        color = if (isOverload) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    )
    Text(
        text = when {
            isOverload -> "Превышен наибольший предел взвешивания (${connectionState.deviceName})"
            reading.isStabilized && reading.weightKg >= 5f ->
                "Стабильный вес сохранён (${connectionState.deviceName})"
            reading.isStabilized -> "Показания стабильны (${connectionState.deviceName})"
            else -> "Стабилизация показаний (${connectionState.deviceName})..."
        },
        style = MaterialTheme.typography.bodyMedium,
        color = if (isOverload) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    )
    reading.telemetry?.let { telemetry ->
        Pv26kTelemetryPanel(telemetry = telemetry, isStabilized = reading.isStabilized, unit = unit)
    }
    if (!reading.isStabilized && !isOverload) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
    if (connectionState.supportsCommands) {
        Pv26kCommandPanel(
            autoPollEnabled = state.autoPollEnabled,
            appendCrLf = state.appendCrLfToCommands,
            onSendCommand = onSendCommand,
            onToggleAutoPoll = onToggleAutoPoll,
            onToggleCrLf = onToggleCrLf
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (connectionState.measurement.source == ru.icasi.weighttracker.domain.model.MeasurementSource.SIMULATOR) {
            Button(onClick = onStartDemo) { Text("Взвеситься ещё раз") }
        }
        OutlinedButton(onClick = onDisconnect) { Text("Отключить") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Pv26kTelemetryPanel(
    telemetry: Pv26kTelemetry,
    isStabilized: Boolean,
    unit: WeightUnit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TelemetryMetric("Брутто", formatWeight(telemetry.grossKg, unit))
                TelemetryMetric("Тара", formatWeight(telemetry.tareKg, unit))
                TelemetryMetric("Нетто", formatWeight(telemetry.netKg, unit))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.BatteryStd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("${telemetry.batteryPercent}%", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LedBadge("НОЛЬ", telemetry.isZero)
            LedBadge("ТАРА", telemetry.isTareActive)
            LedBadge("HOLD", telemetry.isHoldActive)
            LedBadge("СТАБИЛЕН", isStabilized)
            if (telemetry.isOverload) {
                LedBadge("НПВ!", active = true, isWarning = true)
            }
        }
    }
}

@Composable
private fun TelemetryMetric(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun LedBadge(label: String, active: Boolean, isWarning: Boolean = false) {
    val bg = when {
        isWarning -> Color(0xFFFFDAD6)
        active -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    }
    val fg = when {
        isWarning -> Color(0xFF410002)
        active -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(color = bg, shape = RoundedCornerShape(8.dp)) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun Pv26kCommandPanel(
    autoPollEnabled: Boolean,
    appendCrLf: Boolean,
    onSendCommand: (ScaleCommand) -> Unit,
    onToggleAutoPoll: (Boolean) -> Unit,
    onToggleCrLf: (Boolean) -> Unit
) {
    var confirmPowerOff by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (cmd in ScaleCommand.entries) {
                val isPowerOff = cmd == ScaleCommand.POWER_OFF
                AssistChip(
                    onClick = {
                        if (isPowerOff) confirmPowerOff = true else onSendCommand(cmd)
                    },
                    label = { Text(cmd.label) },
                    colors = if (isPowerOff) {
                        AssistChipDefaults.assistChipColors(labelColor = MaterialTheme.colorScheme.error)
                    } else {
                        AssistChipDefaults.assistChipColors()
                    }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = autoPollEnabled,
                onClick = { onToggleAutoPoll(!autoPollEnabled) },
                label = { Text("Авто MSV?;") }
            )
            FilterChip(
                selected = appendCrLf,
                onClick = { onToggleCrLf(!appendCrLf) },
                label = { Text("CR+LF") }
            )
        }
    }

    if (confirmPowerOff) {
        AlertDialog(
            onDismissRequest = { confirmPowerOff = false },
            title = { Text("Выключить весы?") },
            text = { Text("Будет отправлена команда PWR_OFF; на подключённый терминал ПВ-26К.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmPowerOff = false
                        onSendCommand(ScaleCommand.POWER_OFF)
                    }
                ) { Text("Выключить") }
            },
            dismissButton = {
                TextButton(onClick = { confirmPowerOff = false }) { Text("Отмена") }
            }
        )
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
                TextButton(onClick = onNavigateToHistory) { Text("Подробнее") }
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
